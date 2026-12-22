#!/usr/bin/env python3
"""Build the hourly Forever AH snapshot consumed by the Android app.

Python 3 standard library only. Fetches house 18 (EU PvP Alliance / eu-110),
every listed market row, and 30-day hourly history for profession AH materials
listed in the bundled profession guide JSON.
"""

from __future__ import annotations

import argparse
import gzip
import http.client
import io
import json
import os
import ssl
import sys
import threading
import time
import urllib.error
import urllib.request
from concurrent.futures import ThreadPoolExecutor, as_completed
from datetime import datetime, timezone
from pathlib import Path
from typing import Any, Callable
from urllib.parse import urlparse

SCHEMA_VERSION = 1
DEFAULT_HOUSE_KEY = 18
API_BASE = "https://forever-ah.com"
MANIFEST_URL = (
    "https://raw.githubusercontent.com/Gascanio101/forever-ah-watcher/"
    "ah-snapshots/manifest.json"
)
USER_AGENT = "ForeverAHWatcher-snapshot/1.8.1 (Gascanio101/forever-ah-watcher)"
MARKET_PAGE_SIZE = 200
REQUEST_SPACING_S = 0.6
MAX_IN_FLIGHT = 2
MAX_ATTEMPTS = 6
REQUEST_TIMEOUT_S = 15.0
RETRY_BACKOFF_BASE_S = 1.5
RETRY_BACKOFF_CAP_S = 15.0
RETRY_AFTER_CAP_S = 20.0
CIRCUIT_BREAKER_THRESHOLD = 10
RETRYABLE_STATUS = frozenset({429, 500, 502, 503, 504})
COOLDOWN_STATUS = frozenset({429, 503})
HISTORY_FAILURE_RATIO = 0.25
SNAPSHOT_FILE = "snapshot-house-18.json.gz"
MANIFEST_FILE = "manifest.json"
STATUS_FILE = "status.json"

JsonDict = dict[str, Any]
Fetcher = Callable[[str], Any]


def utc_now() -> str:
    return datetime.now(timezone.utc).replace(microsecond=0).isoformat().replace("+00:00", "Z")


def repo_root() -> Path:
    return Path(__file__).resolve().parent.parent


def default_assets_dir() -> Path:
    return repo_root() / "app" / "src" / "main" / "assets"


class _SimpleResponse:
    def __init__(self, status: int, headers: Any, body: bytes) -> None:
        self.status = status
        self.headers = headers
        self._body = body

    def read(self) -> bytes:
        return self._body

    def getcode(self) -> int:
        return self.status

    def __enter__(self) -> "_SimpleResponse":
        return self

    def __exit__(self, *args: object) -> None:
        return None


class KeepAliveOpener:
    """Reuse one HTTP(S) connection per thread so TLS handshakes are not paid on every page."""

    def __init__(self) -> None:
        self._local = threading.local()

    def __call__(self, request: urllib.request.Request, timeout: float = REQUEST_TIMEOUT_S) -> _SimpleResponse:
        parsed = urlparse(request.full_url)
        conn = self._connection(parsed, timeout)
        path = parsed.path or "/"
        if parsed.query:
            path = f"{path}?{parsed.query}"
        headers = {key: value for key, value in request.header_items()}
        try:
            conn.request("GET", path, headers=headers)
            response = conn.getresponse()
            body = response.read()
            status = int(response.status)
            response_headers = response.headers
        except Exception:
            self._reset(parsed)
            raise
        if status >= 400:
            raise urllib.error.HTTPError(
                request.full_url,
                status,
                getattr(response, "reason", ""),
                response_headers,
                io.BytesIO(body),
            )
        return _SimpleResponse(status, response_headers, body)

    def _connection(self, parsed: Any, timeout: float) -> http.client.HTTPConnection:
        key = (parsed.scheme, parsed.hostname, parsed.port)
        cache = getattr(self._local, "connections", None)
        if cache is None:
            cache = {}
            self._local.connections = cache
        conn = cache.get(key)
        if conn is not None:
            return conn
        if parsed.scheme == "https":
            conn = http.client.HTTPSConnection(
                parsed.hostname,
                parsed.port or 443,
                timeout=timeout,
                context=ssl.create_default_context(),
            )
        else:
            conn = http.client.HTTPConnection(parsed.hostname, parsed.port or 80, timeout=timeout)
        cache[key] = conn
        return conn

    def _reset(self, parsed: Any) -> None:
        cache = getattr(self._local, "connections", None) or {}
        key = (parsed.scheme, parsed.hostname, parsed.port)
        conn = cache.pop(key, None)
        if conn is not None:
            try:
                conn.close()
            except Exception:
                pass


class SnapshotAborted(RuntimeError):
    """Raised when the circuit breaker trips; aborts the build without further retries."""


class CircuitBreaker:
    """Aborts the build after CIRCUIT_BREAKER_THRESHOLD consecutive transport/5xx failures.

    A single dead page must never burn minutes of CI time: once Forever AH has failed
    ten times in a row the whole run stops immediately with a clear status message.
    """

    def __init__(self, threshold: int = CIRCUIT_BREAKER_THRESHOLD) -> None:
        self._threshold = max(1, threshold)
        self._lock = threading.Lock()
        self._consecutive = 0
        self._tripped = False
        self._reason = ""

    @property
    def tripped(self) -> bool:
        with self._lock:
            return self._tripped

    def ensure_available(self) -> None:
        with self._lock:
            if self._tripped:
                raise SnapshotAborted(
                    f"circuit breaker open after {self._consecutive} consecutive Forever AH "
                    f"failures (last: {self._reason or 'unknown'}); aborting snapshot build"
                )

    def record_success(self) -> None:
        with self._lock:
            self._consecutive = 0
            self._reason = ""

    def record_failure(self, reason: str) -> None:
        with self._lock:
            self._consecutive += 1
            self._reason = reason
            if self._consecutive >= self._threshold:
                self._tripped = True


def _abort_excepthook(exc_type: Any, exc: Any, tb: Any) -> None:
    if issubclass(exc_type, SnapshotAborted):
        print(f"::error title=Snapshot aborted::{exc}", file=sys.stderr)
        print(f"ABORTED: {exc}", file=sys.stderr)
        return
    sys.__excepthook__(exc_type, exc, tb)


sys.excepthook = _abort_excepthook


class HttpClient:
    def __init__(
        self,
        opener: Callable[..., Any] | None = None,
        spacing_s: float = REQUEST_SPACING_S,
        sleeper: Callable[[float], None] = time.sleep,
        clock: Callable[[], float] = time.monotonic,
        max_in_flight: int = MAX_IN_FLIGHT,
        breaker: CircuitBreaker | None = None,
    ) -> None:
        self._opener = opener or KeepAliveOpener()
        self._spacing_s = spacing_s
        self._sleep = sleeper
        self._clock = clock
        self._next_at = 0.0
        self._pace_lock = threading.Lock()
        self.max_in_flight = max(1, max_in_flight)
        self._breaker = breaker or CircuitBreaker()

    def get_json(self, url: str) -> Any:
        return json.loads(self.get_text(url))

    def get_json_many(self, urls: list[str]) -> list[Any]:
        if not urls:
            return []
        if len(urls) == 1 or self.max_in_flight == 1:
            return [self.get_json(url) for url in urls]
        results: list[Any] = [None] * len(urls)
        workers = min(self.max_in_flight, len(urls))
        with ThreadPoolExecutor(max_workers=workers) as pool:
            futures = {pool.submit(self.get_json, url): index for index, url in enumerate(urls)}
            for future in as_completed(futures):
                results[futures[future]] = future.result()
        return results

    def get_json_many_tolerant(self, urls: list[str]) -> list[Any | None]:
        """Fetch many URLs, returning ``None`` for any request that ultimately fails.

        Circuit breaker trips (``SnapshotAborted``) are always re-raised so a genuinely
        dead API still aborts the run instead of silently producing an empty snapshot.
        """
        if not urls:
            return []
        results: list[Any | None] = [None] * len(urls)
        if len(urls) == 1 or self.max_in_flight == 1:
            for index, url in enumerate(urls):
                results[index] = self._get_json_optional(url)
            return results
        workers = min(self.max_in_flight, len(urls))
        with ThreadPoolExecutor(max_workers=workers) as pool:
            futures = {
                pool.submit(self._get_json_optional, url): index
                for index, url in enumerate(urls)
            }
            for future in as_completed(futures):
                results[futures[future]] = future.result()
        return results

    def _get_json_optional(self, url: str) -> Any | None:
        try:
            return self.get_json(url)
        except SnapshotAborted:
            raise
        except Exception as error:  # noqa: BLE001 - a single bad item must not kill the run
            print(
                f"::warning::Request failed for {url}: {type(error).__name__}: {error}",
                file=sys.stderr,
                flush=True,
            )
            return None

    def get_text(self, url: str) -> str:
        last_error: Exception | None = None
        for attempt in range(MAX_ATTEMPTS):
            self._breaker.ensure_available()
            self._pace()
            request = urllib.request.Request(
                url,
                headers={
                    "Accept": "application/json",
                    "Accept-Encoding": "gzip",
                    "User-Agent": USER_AGENT,
                    "Cache-Control": "no-store",
                    "Connection": "keep-alive",
                },
            )
            try:
                with self._opener(request, timeout=REQUEST_TIMEOUT_S) as response:
                    status = getattr(response, "status", None) or response.getcode()
                    body = response.read()
                    retry_after = None
                    headers = getattr(response, "headers", None)
                    if headers is not None:
                        retry_after = headers.get("Retry-After")
                        encoding = headers.get("Content-Encoding")
                        if encoding and "gzip" in encoding.lower():
                            body = gzip.decompress(body)
                    status_code = int(status)
                    if 200 <= status_code <= 299:
                        self._breaker.record_success()
                        return body.decode("utf-8")
                    last_error = RuntimeError(f"HTTP {status_code} for {url}")
                    if status_code >= 500:
                        self._breaker.record_failure(f"HTTP {status_code}")
                    if status_code not in RETRYABLE_STATUS or attempt == MAX_ATTEMPTS - 1:
                        raise last_error
                    delay = self._backoff_delay(retry_after, attempt)
                    if status_code in COOLDOWN_STATUS:
                        self._cooldown(delay)
                    self._sleep(delay)
            except urllib.error.HTTPError as error:
                last_error = error
                retryable = error.code in RETRYABLE_STATUS
                if error.code >= 500:
                    self._breaker.record_failure(f"HTTP {error.code}")
                if not retryable or attempt == MAX_ATTEMPTS - 1:
                    raise
                retry_after = error.headers.get("Retry-After") if error.headers else None
                delay = self._backoff_delay(retry_after, attempt)
                if error.code in COOLDOWN_STATUS:
                    self._cooldown(delay)
                self._sleep(delay)
            except (urllib.error.URLError, TimeoutError, json.JSONDecodeError, OSError, http.client.HTTPException) as error:
                last_error = error
                self._breaker.record_failure(type(error).__name__)
                if attempt == MAX_ATTEMPTS - 1:
                    raise
                self._sleep(self._backoff_delay(None, attempt))
        raise last_error or RuntimeError(f"Request failed for {url}")

    def _backoff_delay(self, retry_after: str | None, attempt: int) -> float:
        delay = min(RETRY_BACKOFF_BASE_S * (2 ** attempt), RETRY_BACKOFF_CAP_S)
        if retry_after:
            try:
                delay = max(delay, min(float(str(retry_after).strip()), RETRY_AFTER_CAP_S))
            except (AttributeError, TypeError, ValueError):
                pass
        return delay

    def _pace(self) -> None:
        with self._pace_lock:
            now = self._clock()
            wait = self._next_at - now
            if wait > 0:
                self._sleep(wait)
            self._next_at = self._clock() + self._spacing_s

    def _cooldown(self, delay_s: float) -> None:
        """Push every worker back after a 429/503.

        A rate-limiting or restarting server must not be hammered by the other
        in-flight workers while this one is backing off, so the cooldown is stored
        on the shared pace clock instead of only sleeping the current thread.
        """
        try:
            delay = float(delay_s)
        except (TypeError, ValueError):
            return
        if delay <= 0:
            return
        with self._pace_lock:
            self._next_at = max(self._next_at, self._clock() + delay)

    @staticmethod
    def _retry_delay(retry_after: str | None, attempt: int) -> float:
        if retry_after:
            try:
                return float(min(30, max(1, int(retry_after))) + 1)
            except ValueError:
                pass
        return float(min(30, 2 ** attempt))


def profession_ah_material_ids(assets_dir: Path) -> list[int]:
    ids: list[int] = []
    seen: set[int] = set()
    json_files = sorted(assets_dir.glob("*.json"))
    if not json_files:
        raise FileNotFoundError(f"No profession JSON assets in {assets_dir}")
    for path in json_files:
        if path.name == "profession-trainers.json":
            continue
        payload = json.loads(path.read_text(encoding="utf-8"))
        rows = payload if isinstance(payload, list) else payload.get("professions") or []
        if not isinstance(rows, list):
            continue
        for profession in rows:
            if not isinstance(profession, dict):
                continue
            for bracket in profession.get("brackets") or []:
                if not isinstance(bracket, dict):
                    continue
                mats = bracket.get("materials") or bracket.get("mats") or []
                for mat in mats:
                    if not isinstance(mat, dict):
                        continue
                    source = mat.get("source") or mat.get("s")
                    if source == "vendor":
                        continue
                    raw_id = mat.get("itemId", mat.get("id"))
                    if raw_id is None:
                        continue
                    item_id = int(raw_id)
                    if item_id not in seen:
                        seen.add(item_id)
                        ids.append(item_id)
    return ids


def house_last_snapshot(houses: list[JsonDict], house_key: int) -> str | None:
    for house in houses:
        if int(house.get("house_key", -1)) == house_key:
            value = house.get("last_snapshot")
            return str(value) if value else None
    return None


def compact_market_item(row: JsonDict) -> JsonDict | None:
    item = row.get("item") if isinstance(row.get("item"), dict) else row
    if not isinstance(item, dict):
        return None
    item_id = item.get("item_id", row.get("item_id"))
    if item_id is None:
        return None
    current = row.get("current") if isinstance(row.get("current"), dict) else {}
    stats = row.get("stats") if isinstance(row.get("stats"), dict) else {}
    compact: JsonDict = {
        "item_id": int(item_id),
        "name": item.get("name") or f"Item #{item_id}",
        "quality": item.get("quality"),
        "has_icon": bool(item.get("has_icon", True)),
        "item_class": item.get("item_class"),
        "item_subclass": item.get("item_subclass"),
        "min_unit": current.get("min_unit"),
        "quantity": current.get("quantity"),
        "ts": current.get("ts"),
        "market_value": stats.get("market_value"),
    }
    if current.get("median_unit") is not None:
        compact["median_unit"] = current.get("median_unit")
    if stats.get("historical_value") is not None:
        compact["historical_value"] = stats.get("historical_value")
    if stats.get("trend_pct") is not None:
        compact["trend_pct"] = stats.get("trend_pct")
    if stats.get("sold_per_day") is not None:
        compact["sold_per_day"] = stats.get("sold_per_day")
    if stats.get("days_seen") is not None:
        compact["days_seen"] = stats.get("days_seen")
    return compact


def compact_history(payload: JsonDict) -> JsonDict:
    item = payload.get("item") if isinstance(payload.get("item"), dict) else {}
    points = []
    for point in payload.get("points") or []:
        if not isinstance(point, dict):
            continue
        compact_point: JsonDict = {}
        for key in ("ts", "min_unit", "median_unit", "quantity", "listings"):
            if point.get(key) is not None:
                compact_point[key] = point.get(key)
        if compact_point:
            points.append(compact_point)
    series: JsonDict = {
        "resolution": payload.get("resolution") or "hour",
        "points": points,
    }
    if payload.get("from"):
        series["from"] = payload.get("from")
    if payload.get("to"):
        series["to"] = payload.get("to")
    if item.get("name"):
        series["item"] = {"name": item.get("name")}
    return series


def fetch_houses(client: HttpClient, api_base: str) -> list[JsonDict]:
    payload = client.get_json(f"{api_base.rstrip('/')}/v1/houses")
    if isinstance(payload, list):
        return [row for row in payload if isinstance(row, dict)]
    if isinstance(payload, dict):
        rows = payload.get("houses") or payload.get("data") or []
        return [row for row in rows if isinstance(row, dict)]
    raise RuntimeError("Auction house list was not recognized")


def _market_url(api_base: str, house_key: int, offset: int) -> str:
    return (
        f"{api_base.rstrip('/')}/v1/houses/{house_key}/market"
        f"?limit={MARKET_PAGE_SIZE}&offset={offset}"
    )


def _consume_market_page(
    page: Any,
    items: list[JsonDict],
    seen: set[int],
) -> tuple[int, str | None, int | None]:
    if not isinstance(page, dict):
        raise RuntimeError("Market page was not an object")
    as_of = page.get("as_of") if isinstance(page.get("as_of"), str) else None
    total = int(page.get("total") or 0) if page.get("total") is not None else None
    rows = page.get("rows") or []
    added = 0
    for row in rows:
        if not isinstance(row, dict):
            continue
        compact = compact_market_item(row)
        if compact is None:
            continue
        item_id = int(compact["item_id"])
        if item_id in seen:
            continue
        seen.add(item_id)
        items.append(compact)
        added += 1
    return len(rows), as_of, total


def fetch_market_items(client: HttpClient, api_base: str, house_key: int) -> tuple[list[JsonDict], str | None]:
    items: list[JsonDict] = []
    seen: set[int] = set()
    first = client.get_json(_market_url(api_base, house_key, 0))
    row_count, as_of, total = _consume_market_page(first, items, seen)
    print(f"Fetched market offset {row_count}/{total or '?'} ({len(items)} items)", flush=True)
    if row_count == 0:
        return items, as_of
    if total is not None and row_count >= total:
        return items, as_of
    if row_count < MARKET_PAGE_SIZE:
        offset = row_count
        while True:
            page = client.get_json(_market_url(api_base, house_key, offset))
            page_rows, page_as_of, page_total = _consume_market_page(page, items, seen)
            as_of = page_as_of or as_of
            total = page_total if page_total is not None else total
            offset += page_rows
            print(f"Fetched market offset {offset}/{total or '?'} ({len(items)} items)", flush=True)
            if page_rows == 0:
                break
            if total is not None and offset >= total:
                break
            if page_rows < MARKET_PAGE_SIZE:
                break
        return items, as_of

    offsets = list(range(row_count, int(total or row_count), MARKET_PAGE_SIZE))
    pages = client.get_json_many([_market_url(api_base, house_key, offset) for offset in offsets])
    fetched = row_count
    for offset, page in zip(offsets, pages):
        page_rows, page_as_of, page_total = _consume_market_page(page, items, seen)
        as_of = page_as_of or as_of
        total = page_total if page_total is not None else total
        fetched = offset + page_rows
        print(f"Fetched market offset {fetched}/{total or '?'} ({len(items)} items)", flush=True)
        if page_rows == 0:
            break
    if total is not None and fetched < total and items:
        offset = fetched
        while offset < total:
            page = client.get_json(_market_url(api_base, house_key, offset))
            page_rows, page_as_of, page_total = _consume_market_page(page, items, seen)
            as_of = page_as_of or as_of
            total = page_total if page_total is not None else total
            offset += page_rows
            print(f"Fetched market offset {offset}/{total or '?'} ({len(items)} items)", flush=True)
            if page_rows == 0:
                break
    return items, as_of


def _history_url(api_base: str, house_key: int, item_id: int) -> str:
    return f"{api_base.rstrip('/')}/v1/houses/{house_key}/items/{item_id}/history?range=30d"


def fetch_profession_histories(
    client: HttpClient,
    api_base: str,
    house_key: int,
    item_ids: list[int],
) -> dict[str, JsonDict]:
    histories, _failed = fetch_profession_histories_detailed(client, api_base, house_key, item_ids)
    return histories


def fetch_profession_histories_detailed(
    client: HttpClient,
    api_base: str,
    house_key: int,
    item_ids: list[int],
) -> tuple[dict[str, JsonDict], list[int]]:
    """Fetch 30-day histories, tolerating individual item failures.

    A handful of flaky item pages must not throw away a 7,600-item snapshot, so a
    failed history is logged and skipped. The build only aborts when every history
    failed or more than HISTORY_FAILURE_RATIO of them failed.
    """
    histories: dict[str, JsonDict] = {}
    failed: list[int] = []
    total = len(item_ids)
    if total == 0:
        return histories, failed

    urls = [_history_url(api_base, house_key, item_id) for item_id in item_ids]
    payloads = client.get_json_many_tolerant(urls)
    for index, (item_id, payload) in enumerate(zip(item_ids, payloads), start=1):
        if not isinstance(payload, dict):
            failed.append(item_id)
            print(
                f"::warning::Skipping history for item {item_id} ({index}/{total}): "
                "no usable payload after retries",
                file=sys.stderr,
                flush=True,
            )
            continue
        histories[str(item_id)] = compact_history(payload)
        print(f"Fetched history {index}/{total} for item {item_id}", flush=True)

    if not histories:
        raise RuntimeError(
            f"All {total} profession history requests failed; refusing to publish an empty snapshot"
        )
    if failed and len(failed) > HISTORY_FAILURE_RATIO * total:
        raise RuntimeError(
            f"{len(failed)}/{total} profession history requests failed "
            f"({len(failed) / total:.0%} > {HISTORY_FAILURE_RATIO:.0%}); aborting snapshot build"
        )
    return histories, failed


def existing_manifest_snapshot(client: HttpClient, manifest_url: str, house_key: int) -> str | None:
    try:
        payload = client.get_json(manifest_url)
    except Exception:
        return None
    if not isinstance(payload, dict):
        return None
    houses = payload.get("houses")
    if not isinstance(houses, dict):
        return None
    entry = houses.get(str(house_key))
    if not isinstance(entry, dict):
        return None
    value = entry.get("last_snapshot")
    return str(value) if value else None


def write_status(out_dir: Path, changed: bool, reason: str, extra: JsonDict | None = None) -> None:
    payload: JsonDict = {"changed": changed, "reason": reason}
    if extra:
        payload.update(extra)
    (out_dir / STATUS_FILE).write_text(json.dumps(payload, indent=2) + "\n", encoding="utf-8")


def build_snapshot(
    *,
    out_dir: Path,
    api_base: str = API_BASE,
    manifest_url: str = MANIFEST_URL,
    house_key: int = DEFAULT_HOUSE_KEY,
    assets_dir: Path | None = None,
    force: bool = False,
    client: HttpClient | None = None,
) -> JsonDict:
    out_dir.mkdir(parents=True, exist_ok=True)
    http = client or HttpClient()
    assets = assets_dir or default_assets_dir()

    houses = fetch_houses(http, api_base)
    last_snapshot = house_last_snapshot(houses, house_key)
    if not last_snapshot:
        raise RuntimeError(f"House {house_key} is missing last_snapshot")

    previous = None if force else existing_manifest_snapshot(http, manifest_url, house_key)
    if previous and previous == last_snapshot:
        write_status(
            out_dir,
            changed=False,
            reason="last_snapshot unchanged",
            extra={"house_key": house_key, "last_snapshot": last_snapshot},
        )
        return {"changed": False, "last_snapshot": last_snapshot}

    market_items, as_of = fetch_market_items(http, api_base, house_key)
    material_ids = profession_ah_material_ids(assets)
    histories, failed_history_ids = fetch_profession_histories_detailed(
        http, api_base, house_key, material_ids
    )
    failed_history_count = len(failed_history_ids)
    if failed_history_count:
        print(
            f"::warning::{failed_history_count}/{len(material_ids)} profession histories failed "
            f"and were skipped: {failed_history_ids[:25]}",
            file=sys.stderr,
            flush=True,
        )
    generated_at = utc_now()
    snapshot_name = f"snapshot-house-{house_key}.json.gz"
    snapshot = {
        "schema_version": SCHEMA_VERSION,
        "house_key": house_key,
        "last_snapshot": last_snapshot,
        "generated_at": generated_at,
        "houses": houses,
        "market_items": market_items,
        "profession_history_30d": histories,
    }
    raw = json.dumps(snapshot, separators=(",", ":"), ensure_ascii=False).encode("utf-8")
    gz_path = out_dir / snapshot_name
    with gzip.open(gz_path, "wb", compresslevel=9) as handle:
        handle.write(raw)

    houses_updated_at = as_of or last_snapshot
    manifest = {
        "schema_version": SCHEMA_VERSION,
        "generated_at": generated_at,
        "houses_updated_at": houses_updated_at,
        "houses": {
            str(house_key): {
                "last_snapshot": last_snapshot,
                "file": snapshot_name,
                "item_count": len(market_items),
                "history_count": len(histories),
                "bytes_gz": gz_path.stat().st_size,
            }
        },
    }
    (out_dir / MANIFEST_FILE).write_text(
        json.dumps(manifest, indent=2, ensure_ascii=False) + "\n",
        encoding="utf-8",
    )
    write_status(
        out_dir,
        changed=True,
        reason="snapshot rebuilt",
        extra={
            "house_key": house_key,
            "last_snapshot": last_snapshot,
            "item_count": len(market_items),
            "history_count": len(histories),
            "failed_history_count": failed_history_count,
            "bytes_gz": gz_path.stat().st_size,
            "bytes_json": len(raw),
        },
    )
    return {
        "changed": True,
        "last_snapshot": last_snapshot,
        "item_count": len(market_items),
        "history_count": len(histories),
        "failed_history_count": failed_history_count,
        "bytes_gz": gz_path.stat().st_size,
        "bytes_json": len(raw),
        "manifest": manifest,
        "snapshot": snapshot,
    }


def parse_args(argv: list[str] | None = None) -> argparse.Namespace:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--out-dir", default="snapshot-out")
    parser.add_argument("--api-base", default=API_BASE)
    parser.add_argument("--manifest-url", default=MANIFEST_URL)
    parser.add_argument("--house-key", type=int, default=DEFAULT_HOUSE_KEY)
    parser.add_argument("--assets-dir", default=str(default_assets_dir()))
    parser.add_argument("--force", action="store_true", help="Rebuild even if last_snapshot is unchanged")
    parser.add_argument(
        "--spacing",
        type=float,
        default=REQUEST_SPACING_S,
        help="Seconds to wait between Forever AH requests",
    )
    return parser.parse_args(argv)


def env_force() -> bool:
    value = os.environ.get("FORCE", "").strip().lower()
    return value in {"1", "true", "yes", "y"}


def main(argv: list[str] | None = None) -> int:
    args = parse_args(argv)
    force = bool(args.force or env_force())
    client = HttpClient(spacing_s=max(0.0, args.spacing))
    result = build_snapshot(
        out_dir=Path(args.out_dir),
        api_base=args.api_base,
        manifest_url=args.manifest_url,
        house_key=args.house_key,
        assets_dir=Path(args.assets_dir),
        force=force,
        client=client,
    )
    if not result.get("changed"):
        print(
            f"House {args.house_key} last_snapshot {result.get('last_snapshot')} is unchanged; skipping rebuild."
        )
        return 0
    print(
        "Wrote snapshot for house {house}: {items} items, {histories} histories, "
        "{gz} gzip bytes ({raw} JSON bytes), last_snapshot {snap}".format(
            house=args.house_key,
            items=result["item_count"],
            histories=result["history_count"],
            gz=result["bytes_gz"],
            raw=result["bytes_json"],
            snap=result["last_snapshot"],
        )
    )
    failed = result.get("failed_history_count") or 0
    if failed:
        print(f"Skipped {failed} profession histories after retries.", flush=True)
    return 0


if __name__ == "__main__":
    sys.exit(main())
