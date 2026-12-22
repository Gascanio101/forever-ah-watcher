package dev.gabs.foreverahwatcher

import dev.gabs.foreverahwatcher.data.api.decodeSnapshotBytes
import dev.gabs.foreverahwatcher.data.api.parseJsonBody
import dev.gabs.foreverahwatcher.data.parseHouseSnapshot
import dev.gabs.foreverahwatcher.data.parseSnapshotManifest
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SnapshotParseTest {
    @Test
    fun manifestAndGzipSnapshotParseIntoCatalogQuotesAndHistory() {
        val manifest = parseSnapshotManifest(parseJsonBody(MANIFEST))
        assertEquals(1, manifest.schemaVersion)
        assertEquals("2026-12-22T09:02:30Z", manifest.houses.getValue(18).lastSnapshot)
        assertEquals("snapshot-house-18.json.gz", manifest.houses.getValue(18).file)
        assertEquals(2, manifest.houses.getValue(18).itemCount)

        val gzipped = gzip(SNAPSHOT_JSON)
        val parsed = parseHouseSnapshot(parseJsonBody(decodeSnapshotBytes(gzipped)))
        assertEquals(18, parsed.houseKey)
        assertEquals("2026-12-22T09:02:30Z", parsed.lastSnapshot)
        assertEquals(18, parsed.houses.single().houseKey)
        assertEquals("Linen Cloth", parsed.marketItems.first { it.item.itemId == 2589L }.item.name)
        assertEquals(18L, parsed.marketItems.first { it.item.itemId == 2589L }.minUnit)
        assertEquals(20L, parsed.marketItems.first { it.item.itemId == 2589L }.stats.marketValue)
        assertEquals(1, parsed.professionHistory30d.getValue(2589L).points.size)
        assertTrue(decodeSnapshotBytes(SNAPSHOT_JSON.toByteArray()).contains("market_items"))
    }

    private fun gzip(text: String): ByteArray {
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { it.write(text.toByteArray()) }
        return out.toByteArray()
    }

    companion object {
        const val MANIFEST = """
            {
              "schema_version": 1,
              "generated_at": "2026-12-22T10:15:00Z",
              "houses_updated_at": "2026-12-22T09:02:30Z",
              "houses": {
                "18": {
                  "last_snapshot": "2026-12-22T09:02:30Z",
                  "file": "snapshot-house-18.json.gz",
                  "item_count": 2,
                  "history_count": 1,
                  "bytes_gz": 120
                }
              }
            }
        """

        const val SNAPSHOT_JSON = """
            {
              "schema_version": 1,
              "house_key": 18,
              "last_snapshot": "2026-12-22T09:02:30Z",
              "generated_at": "2026-12-22T10:15:00Z",
              "houses": [
                {"house_key":18,"region":"eu","ruleset_id":2,"house_id":110,"name":"Alliance Auction House","last_snapshot":"2026-12-22T09:02:30Z","house_type":"real"}
              ],
              "market_items": [
                {"item_id":2589,"name":"Linen Cloth","quality":"COMMON","has_icon":true,"item_class":"Trade Goods","item_subclass":"Cloth","min_unit":18,"quantity":100,"ts":"2026-12-22T09:02:30Z","market_value":20,"median_unit":22},
                {"item_id":2318,"name":"Light Leather","quality":"COMMON","has_icon":true,"item_class":"Trade Goods","item_subclass":"Leather","min_unit":75,"quantity":40,"ts":"2026-12-22T09:02:30Z","market_value":80}
              ],
              "profession_history_30d": {
                "2589": {"resolution":"hour","item":{"name":"Linen Cloth"},"points":[{"ts":"2026-12-22T09:02:30Z","min_unit":18,"median_unit":22,"quantity":100,"listings":4}]}
              }
            }
        """
    }
}
