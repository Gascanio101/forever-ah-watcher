package dev.gabs.foreverahwatcher.data.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import dev.gabs.foreverahwatcher.domain.FAVOURITES_CATEGORY_NAME

/**
 * v1.0.5 stored watches only. v1.0.6 adds categories and cached card metrics.
 * Every existing watch lands in Favourites. No watch rows are dropped.
 */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        MIGRATION_1_2_SQL.forEach(db::execSQL)
    }
}

val MIGRATION_1_2_SQL = listOf(
    """
    CREATE TABLE IF NOT EXISTS categories (
        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
        name TEXT NOT NULL,
        builtIn INTEGER NOT NULL,
        sortOrder INTEGER NOT NULL
    )
    """.trimIndent(),
    "CREATE UNIQUE INDEX IF NOT EXISTS index_categories_name ON categories (name)",
    "INSERT INTO categories (id, name, builtIn, sortOrder) VALUES (1, '$FAVOURITES_CATEGORY_NAME', 1, 0)",
    "ALTER TABLE watches ADD COLUMN categoryId INTEGER NOT NULL DEFAULT 1",
    "ALTER TABLE watches ADD COLUMN marketValueCopper INTEGER",
    "ALTER TABLE watches ADD COLUMN trendPct REAL",
    "ALTER TABLE watches ADD COLUMN sold24 INTEGER",
    "ALTER TABLE watches ADD COLUMN sure24 INTEGER",
    "ALTER TABLE watches ADD COLUMN added24 INTEGER",
    "ALTER TABLE watches ADD COLUMN supplySignal TEXT",
    "ALTER TABLE watches ADD COLUMN recommendation TEXT",
    "ALTER TABLE watches ADD COLUMN recommendationReason TEXT",
    "ALTER TABLE watches ADD COLUMN dataAsOf TEXT",
    "ALTER TABLE watches ADD COLUMN liquidityLabel TEXT",
)

/**
 * v1.0.6 watches and categories stay in place. v1.0.7 adds the per-item
 * opportunity threshold and the cached medians, listings, and 24h trend.
 */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        MIGRATION_2_3_SQL.forEach(db::execSQL)
    }
}

val MIGRATION_2_3_SQL = listOf(
    "ALTER TABLE watches ADD COLUMN opportunityThresholdPct INTEGER NOT NULL DEFAULT 40",
    "ALTER TABLE watches ADD COLUMN median24Copper INTEGER",
    "ALTER TABLE watches ADD COLUMN median7dCopper INTEGER",
    "ALTER TABLE watches ADD COLUMN median30dCopper INTEGER",
    "ALTER TABLE watches ADD COLUMN listedUnits INTEGER",
    "ALTER TABLE watches ADD COLUMN listingCount INTEGER",
    "ALTER TABLE watches ADD COLUMN price24hAgoCopper INTEGER",
    "ALTER TABLE watches ADD COLUMN soldLastHour INTEGER",
    "ALTER TABLE watches ADD COLUMN addedLastHour INTEGER",
)

/**
 * v1.0.7 watches and categories stay in place. v1.0.8 adds owned profession
 * materials and cached profession quotes.
 */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        MIGRATION_3_4_SQL.forEach(db::execSQL)
    }
}

/**
 * v1.4.0 watches, categories, owned mats, and profession quotes stay in place.
 * v1.5.0 adds the local item catalog and persisted hourly payloads.
 */
val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        MIGRATION_4_5_SQL.forEach(db::execSQL)
    }
}

/**
 * v1.6.0 catalog rows stay in place. v1.7.0 stores per-house catalog quotes
 * so Profit Finder can rank crafts and movers from Room with no extra network.
 */
val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        MIGRATION_5_6_SQL.forEach(db::execSQL)
    }
}

val MIGRATION_5_6_SQL = listOf(
    """
    CREATE TABLE IF NOT EXISTS catalog_quotes (
        houseKey INTEGER NOT NULL,
        itemId INTEGER NOT NULL,
        minUnit INTEGER,
        marketValue INTEGER,
        quantity INTEGER,
        snapshot TEXT,
        fetchedAtEpochMs INTEGER NOT NULL,
        PRIMARY KEY(houseKey, itemId)
    )
    """.trimIndent(),
)

/**
 * v1.8.0 adds non-unique lookup indices for the enabled-watch scan and the
 * per-house watch scan. Data is untouched; only indexes are created.
 */
val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        MIGRATION_6_7_SQL.forEach(db::execSQL)
    }
}

val MIGRATION_6_7_SQL = listOf(
    """
    CREATE INDEX IF NOT EXISTS `index_watches_enabled` ON `watches` (`enabled`)
    """.trimIndent(),
    """
    CREATE INDEX IF NOT EXISTS `index_watches_houseKey` ON `watches` (`houseKey`)
    """.trimIndent(),
)

val MIGRATION_4_5_SQL = listOf(
    """
    CREATE TABLE IF NOT EXISTS catalog_items (
        itemId INTEGER NOT NULL,
        name TEXT NOT NULL,
        nameLower TEXT NOT NULL,
        quality TEXT,
        itemClass TEXT,
        itemSubclass TEXT,
        hasIcon INTEGER NOT NULL,
        PRIMARY KEY(itemId)
    )
    """.trimIndent(),
    "CREATE INDEX IF NOT EXISTS index_catalog_items_nameLower ON catalog_items (nameLower)",
    """
    CREATE TABLE IF NOT EXISTS catalog_sync (
        houseKey INTEGER NOT NULL,
        fetchedAtEpochMs INTEGER NOT NULL,
        snapshot TEXT,
        itemCount INTEGER NOT NULL,
        complete INTEGER NOT NULL,
        PRIMARY KEY(houseKey)
    )
    """.trimIndent(),
    """
    CREATE TABLE IF NOT EXISTS payload_cache (
        kind TEXT NOT NULL,
        cacheKey TEXT NOT NULL,
        json TEXT NOT NULL,
        snapshot TEXT,
        fetchedAtEpochMs INTEGER NOT NULL,
        PRIMARY KEY(kind, cacheKey)
    )
    """.trimIndent(),
)

val MIGRATION_3_4_SQL = listOf(
    """
    CREATE TABLE IF NOT EXISTS owned_mats (
        professionId TEXT NOT NULL,
        bracketId TEXT NOT NULL,
        itemId INTEGER NOT NULL,
        PRIMARY KEY(professionId, bracketId, itemId)
    )
    """.trimIndent(),
    """
    CREATE TABLE IF NOT EXISTS profession_quotes (
        houseKey INTEGER NOT NULL,
        itemId INTEGER NOT NULL,
        minUnit INTEGER,
        median24 INTEGER,
        median7d INTEGER,
        median30d INTEGER,
        snapshot TEXT,
        fetchedAtEpochMs INTEGER NOT NULL,
        PRIMARY KEY(houseKey, itemId)
    )
    """.trimIndent(),
)
