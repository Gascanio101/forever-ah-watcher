package dev.gabs.foreverahwatcher

import dev.gabs.foreverahwatcher.data.db.MIGRATION_1_2_SQL
import dev.gabs.foreverahwatcher.data.db.MIGRATION_2_3_SQL
import dev.gabs.foreverahwatcher.data.db.MIGRATION_3_4_SQL
import dev.gabs.foreverahwatcher.data.db.MIGRATION_4_5_SQL
import dev.gabs.foreverahwatcher.data.db.MIGRATION_5_6_SQL
import dev.gabs.foreverahwatcher.data.db.MIGRATION_6_7_SQL
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class WatchMigrationTest {
    @Test
    fun v105WatchesMoveIntoFavouritesAndKeepTheirPrices() {
        assumeTrue("sqlite3 is required for the migration check", File("/usr/bin/sqlite3").canExecute())
        val db = File.createTempFile("forever-ah-migrate", ".db")
        try {
            sqlite(db, V1_SCHEMA + INSERT_WATCH)
            MIGRATION_1_2_SQL.forEach { sql -> sqlite(db, sql) }
            val row = sqlite(
                db,
                "SELECT name, lastLowestCopper, categoryId, marketValueCopper, recommendation FROM watches WHERE itemId = 2589;",
            ).trim()
            assertEquals("Linen Cloth|4200|1||", row)
            val favourites = sqlite(db, "SELECT id, name, builtIn FROM categories;").trim()
            assertEquals("1|Favourites|1", favourites)
            val count = sqlite(db, "SELECT COUNT(*) FROM watches;").trim()
            assertEquals("1", count)
            sqlite(db, "INSERT INTO categories (name, builtIn, sortOrder) VALUES ('Crafting necessities', 0, 1);")
            sqlite(db, "UPDATE watches SET categoryId = 2 WHERE itemId = 2589;")
            sqlite(db, "UPDATE watches SET categoryId = 1 WHERE categoryId = 2;")
            sqlite(db, "DELETE FROM categories WHERE id = 2 AND builtIn = 0;")
            assertEquals("1", sqlite(db, "SELECT categoryId FROM watches WHERE itemId = 2589;").trim())
            assertEquals("1", sqlite(db, "SELECT COUNT(*) FROM categories;").trim())
            val deletedBuiltIn = sqlite(db, "DELETE FROM categories WHERE id = 1 AND builtIn = 0; SELECT COUNT(*) FROM categories;")
            assertTrue(deletedBuiltIn.trim().endsWith("1"))
        } finally {
            db.delete()
        }
    }

    @Test
    fun v106MigrationKeepsCategoriesAndDefaultsTheOpportunityThreshold() {
        assumeTrue("sqlite3 is required for the migration check", File("/usr/bin/sqlite3").canExecute())
        val db = File.createTempFile("forever-ah-migrate-v3", ".db")
        try {
            sqlite(db, V1_SCHEMA + INSERT_WATCH)
            MIGRATION_1_2_SQL.forEach { sql -> sqlite(db, sql) }
            sqlite(db, "INSERT INTO categories (name, builtIn, sortOrder) VALUES ('Crafting necessities', 0, 1);")
            sqlite(db, "UPDATE watches SET categoryId = 2, lastLowestCopper = 430 WHERE itemId = 2589;")
            MIGRATION_2_3_SQL.forEach { sql -> sqlite(db, sql) }
            val row = sqlite(
                db,
                "SELECT name, categoryId, lastLowestCopper, opportunityThresholdPct, median7dCopper FROM watches WHERE itemId = 2589;",
            ).trim()
            assertEquals("Linen Cloth|2|430|40|", row)
            assertEquals("2", sqlite(db, "SELECT COUNT(*) FROM categories;").trim())
            assertEquals("Crafting necessities", sqlite(db, "SELECT name FROM categories WHERE id = 2;").trim())
        } finally {
            db.delete()
        }
    }

    @Test
    fun v107MigrationKeepsWatchesAndCategoriesAndStoresOwnedMats() {
        assumeTrue("sqlite3 is required for the migration check", File("/usr/bin/sqlite3").canExecute())
        val db = File.createTempFile("forever-ah-migrate-v4", ".db")
        try {
            sqlite(db, V1_SCHEMA + INSERT_WATCH)
            MIGRATION_1_2_SQL.forEach { sql -> sqlite(db, sql) }
            sqlite(db, "INSERT INTO categories (name, builtIn, sortOrder) VALUES ('Crafting', 0, 1);")
            sqlite(db, "UPDATE watches SET categoryId = 2, lastLowestCopper = 430 WHERE itemId = 2589;")
            MIGRATION_2_3_SQL.forEach { sql -> sqlite(db, sql) }
            MIGRATION_3_4_SQL.forEach { sql -> sqlite(db, sql) }
            assertEquals("Linen Cloth|2|430", sqlite(db, "SELECT name, categoryId, lastLowestCopper FROM watches WHERE itemId = 2589;").trim())
            assertEquals("2", sqlite(db, "SELECT COUNT(*) FROM categories;").trim())
            assertEquals("Crafting", sqlite(db, "SELECT name FROM categories WHERE id = 2;").trim())
            sqlite(db, "INSERT INTO owned_mats (professionId, bracketId, itemId) VALUES ('enchanting', '1-75', 10940);")
            sqlite(db, "INSERT INTO owned_mats (professionId, bracketId, itemId) VALUES ('enchanting', '75-150', 10940);")
            assertEquals("2", sqlite(db, "SELECT COUNT(*) FROM owned_mats;").trim())
            assertEquals(
                "enchanting|1-75|10940",
                sqlite(db, "SELECT professionId, bracketId, itemId FROM owned_mats WHERE bracketId = '1-75';").trim(),
            )
            sqlite(db, "DELETE FROM owned_mats WHERE professionId = 'enchanting' AND bracketId = '1-75' AND itemId = 10940;")
            assertEquals("1", sqlite(db, "SELECT COUNT(*) FROM owned_mats;").trim())
            sqlite(
                db,
                "INSERT INTO profession_quotes (houseKey, itemId, minUnit, median7d, fetchedAtEpochMs) VALUES (18, 10940, 420, 500, 1);",
            )
            assertEquals("420|500", sqlite(db, "SELECT minUnit, median7d FROM profession_quotes WHERE itemId = 10940;").trim())
        } finally {
            db.delete()
        }
    }

    @Test
    fun v140MigrationKeepsProfessionQuotesAndAddsTheLocalCatalog() {
        assumeTrue("sqlite3 is required for the migration check", File("/usr/bin/sqlite3").canExecute())
        val db = File.createTempFile("forever-ah-migrate-v5", ".db")
        try {
            sqlite(db, V1_SCHEMA + INSERT_WATCH)
            MIGRATION_1_2_SQL.forEach { sql -> sqlite(db, sql) }
            MIGRATION_2_3_SQL.forEach { sql -> sqlite(db, sql) }
            MIGRATION_3_4_SQL.forEach { sql -> sqlite(db, sql) }
            sqlite(
                db,
                "INSERT INTO profession_quotes (houseKey, itemId, minUnit, median7d, fetchedAtEpochMs) VALUES (18, 10940, 420, 500, 1);",
            )
            MIGRATION_4_5_SQL.forEach { sql -> sqlite(db, sql) }
            assertEquals("420|500", sqlite(db, "SELECT minUnit, median7d FROM profession_quotes WHERE itemId = 10940;").trim())
            sqlite(
                db,
                "INSERT INTO catalog_items (itemId, name, nameLower, quality, itemClass, itemSubclass, hasIcon) VALUES (2589, 'Linen Cloth', 'linen cloth', 'COMMON', 'Trade Goods', 'Cloth', 1);",
            )
            assertEquals("Linen Cloth", sqlite(db, "SELECT name FROM catalog_items WHERE itemId = 2589;").trim())
            sqlite(
                db,
                "INSERT INTO payload_cache (kind, cacheKey, json, snapshot, fetchedAtEpochMs) VALUES ('history', '18:2589:DAYS_7', '{}', 'snap', 1);",
            )
            assertEquals("1", sqlite(db, "SELECT COUNT(*) FROM payload_cache;").trim())
            MIGRATION_5_6_SQL.forEach { sql -> sqlite(db, sql) }
            sqlite(
                db,
                "INSERT INTO catalog_quotes (houseKey, itemId, minUnit, marketValue, quantity, snapshot, fetchedAtEpochMs) VALUES (18, 14047, 488, 520, 10477, 'snap', 1);",
            )
            assertEquals("488|520|10477", sqlite(db, "SELECT minUnit, marketValue, quantity FROM catalog_quotes WHERE itemId = 14047;").trim())
            assertEquals("Linen Cloth", sqlite(db, "SELECT name FROM catalog_items WHERE itemId = 2589;").trim())
            MIGRATION_6_7_SQL.forEach { sql -> sqlite(db, sql) }
            assertEquals("Linen Cloth|1|18", sqlite(db, "SELECT name, enabled, houseKey FROM watches WHERE itemId = 2589;").trim())
            assertEquals("1", sqlite(db, "SELECT COUNT(*) FROM watches;").trim())
            val indexes = sqlite(db, "SELECT name FROM sqlite_master WHERE type = 'index' AND tbl_name = 'watches' ORDER BY name;")
            assertTrue(indexes.contains("index_watches_enabled"))
            assertTrue(indexes.contains("index_watches_houseKey"))
            assertTrue(indexes.contains("index_watches_itemId_houseKey"))
        } finally {
            db.delete()
        }
    }

    @Test
    fun v170MigrationAddsWatchLookupIndexesWithoutDroppingRows() {
        assumeTrue("sqlite3 is required for the migration check", File("/usr/bin/sqlite3").canExecute())
        val db = File.createTempFile("forever-ah-migrate-v7", ".db")
        try {
            sqlite(db, V1_SCHEMA + INSERT_WATCH)
            MIGRATION_1_2_SQL.forEach { sql -> sqlite(db, sql) }
            MIGRATION_2_3_SQL.forEach { sql -> sqlite(db, sql) }
            MIGRATION_3_4_SQL.forEach { sql -> sqlite(db, sql) }
            MIGRATION_4_5_SQL.forEach { sql -> sqlite(db, sql) }
            MIGRATION_5_6_SQL.forEach { sql -> sqlite(db, sql) }
            sqlite(
                db,
                "INSERT INTO watches (itemId, name, quality, houseKey, targetCopper, mode, enabled, consecutiveHours, snapshotComplete, snapshotJson) VALUES (2318, 'Light Leather', 'COMMON', 18, 80, 'BUY', 1, 0, 1, 'lots');",
            )
            MIGRATION_6_7_SQL.forEach { sql -> sqlite(db, sql) }
            assertEquals("2", sqlite(db, "SELECT COUNT(*) FROM watches;").trim())
            assertEquals("lots", sqlite(db, "SELECT snapshotJson FROM watches WHERE itemId = 2318;").trim())
            assertEquals("Linen Cloth", sqlite(db, "SELECT name FROM watches WHERE itemId = 2589;").trim())
            val indexes = sqlite(db, "SELECT name FROM sqlite_master WHERE type = 'index' AND tbl_name = 'watches' ORDER BY name;")
            assertTrue(indexes.contains("index_watches_enabled"))
            assertTrue(indexes.contains("index_watches_houseKey"))
        } finally {
            db.delete()
        }
    }

    private fun sqlite(db: File, sql: String): String {
        val process = ProcessBuilder("sqlite3", "-separator", "|", db.absolutePath, sql)
            .redirectErrorStream(true)
            .start()
        val output = process.inputStream.bufferedReader().readText()
        val code = process.waitFor()
        assertEquals("sqlite failed: $output\n$sql", 0, code)
        return output
    }

    private companion object {
        const val V1_SCHEMA = """
            CREATE TABLE watches (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                itemId INTEGER NOT NULL,
                name TEXT NOT NULL,
                quality TEXT,
                houseKey INTEGER NOT NULL,
                targetCopper INTEGER NOT NULL,
                mode TEXT NOT NULL,
                enabled INTEGER NOT NULL,
                consecutiveHours INTEGER NOT NULL,
                lastTickAtEpochMs INTEGER,
                lastNotifiedSnapshot TEXT,
                lastCheckedAtEpochMs INTEGER,
                lastLowestCopper INTEGER,
                lastMatchUnits INTEGER,
                soldEstimateUnits REAL,
                soldSource TEXT,
                soldLabel TEXT,
                snapshotJson TEXT,
                snapshotAsOf TEXT,
                snapshotComplete INTEGER NOT NULL,
                lastError TEXT
            );
            CREATE UNIQUE INDEX index_watches_itemId_houseKey ON watches (itemId, houseKey);
        """
        const val INSERT_WATCH = """
            INSERT INTO watches (
                itemId, name, quality, houseKey, targetCopper, mode, enabled, consecutiveHours,
                lastLowestCopper, snapshotComplete
            ) VALUES (2589, 'Linen Cloth', 'COMMON', 18, 5000, 'BUY', 1, 2, 4200, 1);
        """
    }
}
