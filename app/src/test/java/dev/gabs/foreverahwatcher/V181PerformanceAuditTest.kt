package dev.gabs.foreverahwatcher

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.gabs.foreverahwatcher.CachedLatest
import dev.gabs.foreverahwatcher.data.LocalMarketStore
import dev.gabs.foreverahwatcher.data.api.ForeverAhApi
import dev.gabs.foreverahwatcher.data.db.AppDatabase
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class V181PerformanceAuditTest {
    @Test
    fun marketPageSizeIs200ToHalveCatalogPages() {
        assertEquals(200, ForeverAhApi.MARKET_PAGE_SIZE)
    }

    @Test
    fun latestBatchReturnsCachedQuotesInBulk() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val api = ForeverAhApi(OkHttpClient(), baseUrl = "https://example.invalid")
            val store = LocalMarketStore(
                dao = db.catalogDao(),
                api = api,
                transact = { block -> block() },
                clock = { 1_700_000_000_000L },
            )
            val snap = "2026-12-22T18:02:34Z"
            store.saveLatest(18, 2589L, CachedLatest(copper = 450L, ts = snap), snap)
            store.saveLatest(18, 2318L, CachedLatest(copper = 820L, ts = snap), snap)

            val batch = store.latestBatch(
                houseKey = 18,
                itemIds = listOf(2589L, 2318L, 9999L),
                currentSnapshot = snap,
                force = false,
            )
            assertEquals(2, batch.size)
            assertEquals(450L, batch[2589L]?.copper)
            assertEquals(820L, batch[2318L]?.copper)
            assertFalse(batch.containsKey(9999L))

            val forced = store.latestBatch(18, listOf(2589L), snap, force = true)
            assertTrue(forced.isEmpty())
        } finally {
            db.close()
        }
    }
}
