#!/usr/bin/env python3
"""Unit tests for scripts/build_snapshot.py using a local mock Forever AH API."""

from __future__ import annotations

import gzip
import io
import json
import threading
import unittest
import urllib.error
import urllib.request
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from tempfile import TemporaryDirectory
from urllib.parse import parse_qs, urlparse

import build_snapshot


ASSETS = Path(__file__).resolve().parent.parent / "app" / "src" / "main" / "assets"
SNAPSHOT = "2026-12-22T09:02:30Z"


class MockAhHandler(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"
    snapshot = SNAPSHOT
    manifest_snapshot = None
    requests: list[str] = []

    def log_message(self, format: str, *args) -> None:  # noqa: A003
        return

    def do_GET(self) -> None:  # noqa: N802
        type(self).requests.append(self.path)
        parsed = urlparse(self.path)
        body = self._body(parsed)
        if body is None:
            self.send_response(404)
            self.end_headers()
            self.wfile.write(b'{"error":"missing"}')
            return
        payload = json.dumps(body).encode("utf-8")
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(payload)))
        self.end_headers()
        self.wfile.write(payload)

    def _body(self, parsed):
        path = parsed.path
        query = parse_qs(parsed.query)
        if path == "/manifest.json":
            if not type(self).manifest_snapshot:
                return None
            return {
                "schema_version": 1,
                "houses": {"18": {"last_snapshot": type(self).manifest_snapshot}},
            }
        if path == "/v1/houses":
            return [
                {
                    "house_key": 18,
                    "region": "eu",
                    "ruleset_id": 2,
                    "house_id": 110,
                    "name": "Alliance Auction House",
                    "last_snapshot": type(self).snapshot,
                    "house_type": "real",
                }
            ]
        if path == "/v1/houses/18/market":
            offset = int((query.get("offset") or ["0"])[0])
            limit = int((query.get("limit") or ["100"])[0])
            rows = MARKET_ROWS[offset : offset + limit]
            return {"as_of": type(self).snapshot, "total": len(MARKET_ROWS), "rows": rows}
        if path.startswith("/v1/houses/18/items/") and path.endswith("/history"):
            item_id = path.split("/")[5]
            return {
                "resolution": "hour",
                "from": "2026-12-15T10:00:00Z",
                "to": type(self).snapshot,
                "item": {"item_id": int(item_id), "name": f"Item {item_id}"},
                "points": [
                    {
                        "ts": type(self).snapshot,
                        "min_unit": 15,
                        "median_unit": 18,
                        "mean_unit": 999999,
                        "quantity": 10,
                        "listings": 2,
                    }
                ],
            }
        return None


MARKET_ROWS = [
    {
        "item": {
            "item_id": 2589,
            "name": "Linen Cloth",
            "quality": "COMMON",
            "item_class": "Trade Goods",
            "item_subclass": "Cloth",
            "has_icon": True,
        },
        "current": {
            "ts": SNAPSHOT,
            "min_unit": 18,
            "median_unit": 22,
            "quantity": 100,
            "listings": 4,
        },
        "stats": {
            "market_value": 20,
            "historical_value": 21,
            "trend_pct": -1.5,
            "days_seen": 14,
            "sold_per_day": 12.0,
        },
    },
    {
        "item": {
            "item_id": 2318,
            "name": "Light Leather",
            "quality": "COMMON",
            "item_class": "Trade Goods",
            "item_subclass": "Leather",
            "has_icon": True,
        },
        "current": {"ts": SNAPSHOT, "min_unit": 75, "quantity": 40},
        "stats": {"market_value": 80},
    },
]


class BuildSnapshotTest(unittest.TestCase):
    def setUp(self) -> None:
        MockAhHandler.snapshot = SNAPSHOT
        MockAhHandler.manifest_snapshot = None
        MockAhHandler.requests = []
        self.server = ThreadingHTTPServer(("127.0.0.1", 0), MockAhHandler)
        self.thread = threading.Thread(target=self.server.serve_forever, daemon=True)
        self.thread.start()
        host, port = self.server.server_address
        self.base = f"http://{host}:{port}"
        self.client = build_snapshot.HttpClient(spacing_s=0, max_in_flight=1)

    def tearDown(self) -> None:
        self.server.shutdown()
        self.server.server_close()

    def test_profession_ids_match_bundled_ah_materials(self) -> None:
        ids = build_snapshot.profession_ah_material_ids(ASSETS)
        self.assertEqual(84, len(ids))
        self.assertIn(2589, ids)
        self.assertIn(2318, ids)
        self.assertNotIn(2320, ids)  # Coarse Thread is a vendor supply

    def test_build_writes_compact_gzip_and_manifest(self) -> None:
        with TemporaryDirectory() as tmp:
            out = Path(tmp)
            result = build_snapshot.build_snapshot(
                out_dir=out,
                api_base=self.base,
                manifest_url=f"{self.base}/manifest.json",
                assets_dir=ASSETS,
                force=True,
                client=self.client,
            )
            self.assertTrue(result["changed"])
            manifest = json.loads((out / "manifest.json").read_text(encoding="utf-8"))
            self.assertEqual(1, manifest["schema_version"])
            house = manifest["houses"]["18"]
            self.assertEqual(SNAPSHOT, house["last_snapshot"])
            self.assertEqual("snapshot-house-18.json.gz", house["file"])
            self.assertEqual(2, house["item_count"])
            self.assertEqual(84, house["history_count"])
            gz_path = out / "snapshot-house-18.json.gz"
            self.assertEqual(gz_path.stat().st_size, house["bytes_gz"])
            with gzip.open(gz_path, "rt", encoding="utf-8") as handle:
                snapshot = json.load(handle)
            self.assertEqual(1, snapshot["schema_version"])
            self.assertEqual(18, snapshot["house_key"])
            self.assertEqual(SNAPSHOT, snapshot["last_snapshot"])
            self.assertEqual(2, len(snapshot["market_items"]))
            linen = snapshot["market_items"][0]
            self.assertEqual(2589, linen["item_id"])
            self.assertEqual("Linen Cloth", linen["name"])
            self.assertEqual("COMMON", linen["quality"])
            self.assertEqual("Cloth", linen["item_subclass"])
            self.assertEqual(18, linen["min_unit"])
            self.assertEqual(100, linen["quantity"])
            self.assertEqual(20, linen["market_value"])
            self.assertIn("2589", snapshot["profession_history_30d"])
            point = snapshot["profession_history_30d"]["2589"]["points"][0]
            self.assertEqual(15, point["min_unit"])
            self.assertNotIn("mean_unit", point)
            self.assertEqual(1, len(snapshot["houses"]))
            self.assertEqual(18, snapshot["houses"][0]["house_key"])
            status = json.loads((out / "status.json").read_text(encoding="utf-8"))
            self.assertTrue(status["changed"])

    def test_unchanged_snapshot_skips_rebuild_unless_forced(self) -> None:
        MockAhHandler.manifest_snapshot = SNAPSHOT
        with TemporaryDirectory() as tmp:
            out = Path(tmp)
            skipped = build_snapshot.build_snapshot(
                out_dir=out,
                api_base=self.base,
                manifest_url=f"{self.base}/manifest.json",
                assets_dir=ASSETS,
                force=False,
                client=self.client,
            )
            self.assertFalse(skipped["changed"])
            self.assertFalse((out / "snapshot-house-18.json.gz").exists())
            market_calls = [path for path in MockAhHandler.requests if "/market" in path]
            self.assertEqual([], market_calls)

            rebuilt = build_snapshot.build_snapshot(
                out_dir=out,
                api_base=self.base,
                manifest_url=f"{self.base}/manifest.json",
                assets_dir=ASSETS,
                force=True,
                client=self.client,
            )
            self.assertTrue(rebuilt["changed"])
            self.assertTrue((out / "snapshot-house-18.json.gz").exists())

    def test_market_pages_use_the_api_limit_of_200(self) -> None:
        self.assertEqual(200, build_snapshot.MARKET_PAGE_SIZE)
        with TemporaryDirectory() as tmp:
            build_snapshot.build_snapshot(
                out_dir=Path(tmp),
                api_base=self.base,
                manifest_url=f"{self.base}/manifest.json",
                assets_dir=ASSETS,
                force=True,
                client=self.client,
            )
            market_calls = [path for path in MockAhHandler.requests if "/market" in path]
            self.assertTrue(market_calls)
            self.assertTrue(all("limit=200" in path for path in market_calls))

    def test_parallel_history_fetch_keeps_every_item(self) -> None:
        client = build_snapshot.HttpClient(spacing_s=0, max_in_flight=4)
        ids = build_snapshot.profession_ah_material_ids(ASSETS)[:8]
        histories = build_snapshot.fetch_profession_histories(client, self.base, 18, ids)
        self.assertEqual(set(str(item_id) for item_id in ids), set(histories))

    def test_retry_budget_timeout_and_capped_backoff(self) -> None:
        self.assertEqual(6, build_snapshot.MAX_ATTEMPTS)
        self.assertEqual(15.0, build_snapshot.REQUEST_TIMEOUT_S)
        self.assertEqual(2, build_snapshot.MAX_IN_FLIGHT)
        self.assertEqual(0.6, build_snapshot.REQUEST_SPACING_S)
        self.assertEqual(10, build_snapshot.CIRCUIT_BREAKER_THRESHOLD)
        client = build_snapshot.HttpClient(spacing_s=0, sleeper=lambda _delay: None)
        self.assertEqual(1.5, client._backoff_delay(None, 0))
        self.assertEqual(3.0, client._backoff_delay(None, 1))
        self.assertEqual(6.0, client._backoff_delay(None, 2))
        self.assertEqual(15.0, client._backoff_delay(None, 8))
        self.assertEqual(20.0, client._backoff_delay("30", 0))
        self.assertEqual(2.0, client._backoff_delay("2", 0))

    def test_http_client_stops_after_six_attempts(self) -> None:
        calls = {"count": 0}

        def opener(request: urllib.request.Request, timeout: float = 15.0):
            calls["count"] += 1
            self.assertEqual(15.0, timeout)
            raise urllib.error.HTTPError(request.full_url, 503, "busy", {}, io.BytesIO(b""))

        client = build_snapshot.HttpClient(
            opener=opener,
            spacing_s=0,
            sleeper=lambda _delay: None,
            breaker=build_snapshot.CircuitBreaker(threshold=50),
        )
        with self.assertRaises(urllib.error.HTTPError):
            client.get_text(f"{self.base}/v1/houses")
        self.assertEqual(6, calls["count"])

    def test_circuit_breaker_aborts_after_ten_consecutive_failures(self) -> None:
        breaker = build_snapshot.CircuitBreaker()
        calls = {"count": 0}

        def opener(request: urllib.request.Request, timeout: float = 15.0):
            calls["count"] += 1
            raise urllib.error.URLError("timed out")

        client = build_snapshot.HttpClient(
            opener=opener,
            spacing_s=0,
            sleeper=lambda _delay: None,
            breaker=breaker,
        )
        with self.assertRaises(urllib.error.URLError):
            client.get_text("https://forever-ah.com/v1/houses")
        self.assertEqual(6, calls["count"])
        self.assertFalse(breaker.tripped)
        with self.assertRaises(build_snapshot.SnapshotAborted):
            client.get_text("https://forever-ah.com/v1/houses")
        self.assertTrue(breaker.tripped)
        self.assertEqual(10, calls["count"])
        with self.assertRaises(build_snapshot.SnapshotAborted):
            breaker.ensure_available()

    def test_circuit_breaker_resets_after_a_success(self) -> None:
        breaker = build_snapshot.CircuitBreaker(threshold=5)
        breaker.record_failure("HTTP 503")
        breaker.record_failure("HTTP 503")
        breaker.record_success()
        breaker.record_failure("HTTP 503")
        self.assertFalse(breaker.tripped)
        breaker.ensure_available()


if __name__ == "__main__":
    unittest.main()
