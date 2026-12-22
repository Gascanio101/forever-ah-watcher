package dev.gabs.foreverahwatcher.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import dev.gabs.foreverahwatcher.domain.FAVOURITES_CATEGORY_ID
import dev.gabs.foreverahwatcher.domain.FAVOURITES_CATEGORY_NAME

@Database(
    entities = [
        WatchEntity::class,
        CategoryEntity::class,
        OwnedMatEntity::class,
        ProfessionQuoteEntity::class,
        CatalogItemEntity::class,
        CatalogSyncEntity::class,
        PayloadCacheEntity::class,
        CatalogQuoteEntity::class,
    ],
    version = 7,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun watchDao(): WatchDao
    abstract fun categoryDao(): CategoryDao
    abstract fun professionDao(): ProfessionDao
    abstract fun catalogDao(): CatalogDao

    companion object {
        fun create(context: Context): AppDatabase {
            return Room.databaseBuilder(context, AppDatabase::class.java, "forever-ah.db")
                .addMigrations(
                    MIGRATION_1_2,
                    MIGRATION_2_3,
                    MIGRATION_3_4,
                    MIGRATION_4_5,
                    MIGRATION_5_6,
                    MIGRATION_6_7,
                )
                .addCallback(object : Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            "INSERT OR IGNORE INTO categories (id, name, builtIn, sortOrder) VALUES ($FAVOURITES_CATEGORY_ID, '$FAVOURITES_CATEGORY_NAME', 1, 0)",
                        )
                    }
                })
                .build()
        }
    }
}
