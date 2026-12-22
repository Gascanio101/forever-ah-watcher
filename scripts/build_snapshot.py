#!/usr/bin/env python3
"""Build the hourly Forever AH snapshot consumed by the Android app.

Python 3 standard library only. Fetches house 18 (EU PvP Alliance / eu-110),
every listed market row, and 30-day hourly history for profession AH materials
listed in the bundled profession guide JSON.
"""

from __future__ import annotations

import argparse
import gzip
import json
import os
import sys
import time
import urllib.error
import urllib.request
from datetime import datetime, timezone
from pathlib import Path
from typing import Any, Callable

SCHEMA_VERSION = 1
DEFAULT_HOUSE_KEY = 18
API_BASE = "https://forever-ah.com"
MANIFEST_URL = (
    "https://raw.githubusercontent.com/Gascanio101/forever-ah-watcher/"
    "ah-snapshots/manifest.json"
)
USER_AGENT = "ForeverAHWatcher-snapshot/1.6.0 (Gascanio101/forever-ah-watcher)"
MARKET_PAGE_SIZE = 100
REQUEST_SPACING_S = 1.0
MAX_ATTEMPTS = 8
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


class HttpClient:
    def __init__(
        self,
        opener: Callable[..., Any] | None = None,
        spacing_s: float = REQUEST_SPACING_S,
        sleeper: Callable[[float], None] = time.sleep,
        clock: Callable[[], float] = time.monotonic,
    ) -> None:
        self._opener = opener or urllib.request.urlopen
        self._spacing_s = spacing_s
        self._sleep = sleeper
        self._clock = clock
        self._next_at = 0.0

    def get_json(self, url: str) -> Any:
        return json.loads(self.get_text(url))

    def get_text(self, url: str) -> str:
        last_error: Exception | None = None
        for attempt in range(MAX_ATTEMPTS):
            self._pace()
            request = urllib.request.Request(
                url,
                headers={
                    "Accept": "application/json",
                    "User-Agent": USER_AGENT,
                    "Cache-Control": "no-store",
                },
            )
            try:
                with self._opener(request, timeout=60) as response:
                    status = getattr(response, "status", None) or response.getcode()
                    body = response.read()
                    retry_after = None
                    headers = getattr(response, "headers", None)
                    if headers is not None:
                        retry_after = headers.get("Retry-After")
                    if 200 <= int(status) <= 299:
                        return body.decode("utf-8")
                    last_error = RuntimeError(f"HTTP {status} for {url}")
                    if int(status) not in {429, 500, 502, 503, 504} or attempt == MAX_ATTEMPTS - 1:
                        raise last_error
                    self._sleep(self._retry_delay(retry_after, attempt))
            except urllib.error.HTTPError as error:
                last_error = error
                retryable = error.code in {429, 500, 502, 503, 504}
                if not retryable or attempt == MAX_ATTEMPTS - 1:
                    raise
                retry_after = error.headers.get("Retry-After") if error.headers else None
                self._sleep(self._retry_delay(retry_after, attempt))
            except (urllib.error.URLError, TimeoutError, json.JSONDecodeError) as error:
                last_error = error
                if attempt == MAX_ATTEMPTS - 1:
                    raise
                self._sleep(2.0 * (attempt + 1))
        raise last_error or RuntimeError(f"Request failed for {url}")

    def _pace(self) -> None:
        now = self._clock()
        wait = self._next_at - now
        if wait > 0:
            self._sleep(wait)
        self._next_at = self._clock() + self._spacing_s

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


def fetch_market_items(client: HttpClient, api_base: str, house_key: int) -> tuple[list[JsonDict], str | None]:
    items: list[JsonDict] = []
    seen: set[int] = set()
    offset = 0
    total = None
    as_of = None
    while True:
        url = (
            f"{api_base.rstrip('/')}/v1/houses/{house_key}/market"
            f"?limit={MARKET_PAGE_SIZE}&offset={offset}"
        )
        page = client.get_json(url)
        if not isinstance(page, dict):
            raise RuntimeError("Market page was not an object")
        as_of = page.get("as_of") or as_of
        if total is None:
            total = int(page.get("total") or 0)
        rows = page.get("rows") or []
        if not rows:
            break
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
        offset += len(rows)
        print(f"Fetched market offset {offset}/{total or '?'} ({len(items)} items)", flush=True)
        if total is not None and offset >= total:
            break
        if len(rows) < MARKET_PAGE_SIZE:
            break
    return items, as_of if isinstance(as_of, str) else None


def fetch_profession_histories(
    client: HttpClient,
    api_base: str,
    house_key: int,
    item_ids: list[int],
) -> dict[str, JsonDict]:
    histories: dict[str, JsonDict] = {}
    for index, item_id in enumerate(item_ids, start=1):
        url = f"{api_base.rstrip('/')}/v1/houses/{house_key}/items/{item_id}/history?range=30d"
        payload = client.get_json(url)
        if not isinstance(payload, dict):
            raise RuntimeError(f"History for item {item_id} was not an object")
        histories[str(item_id)] = compact_history(payload)
        print(f"Fetched history {index}/{len(item_ids)} for item {item_id}", flush=True)
    return histories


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
    histories = fetch_profession_histories(http, api_base, house_key, material_ids)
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
            "bytes_gz": gz_path.stat().st_size,
            "bytes_json": len(raw),
        },
    )
    return {
        "changed": True,
        "last_snapshot": last_snapshot,
        "item_count": len(market_items),
        "history_count": len(histories),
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
    return 0


if __name__ == "__main__":
    sys.exit(main())
