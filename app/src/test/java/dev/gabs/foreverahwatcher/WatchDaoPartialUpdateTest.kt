package dev.gabs.foreverahwatcher

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.gabs.foreverahwatcher.data.db.AppDatabase
import dev.gabs.foreverahwatcher.data.db.CatalogQuoteEntity
import dev.gabs.foreverahwatcher.data.db.ProfessionQuoteEntity
import dev.gabs.foreverahwatcher.data.db.WatchEntity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class WatchDaoPartialUpdateTest {
    @Test
    fun checkErrorUpdateLeavesSnapshotJsonUntouched() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val dao = db.watchDao()
        val id = dao.insert(
            WatchEntity(
                itemId = 2589,
                name = "Linen Cloth",
                quality = "COMMON",
                houseKey = 18,
                targetCopper = 50,
                mode = "BUY",
                enabled = true,
                snapshotJson = "cached-lots",
                snapshotAsOf = "snap-1",
                snapshotComplete = true,
                lastLowestCopper = 18,
            ),
        )
        dao.updateCheckError(id, lastCheckedAtEpochMs = 42L, lastError = "timeout")
        val afterError = dao.find(2589, 18)!!
        assertEquals("cached-lots", afterError.snapshotJson)
        assertEquals("snap-1", afterError.snapshotAsOf)
        assertEquals(18L, afterError.lastLowestCopper)
        assertEquals("timeout", afterError.lastError)
        assertEquals(42L, afterError.lastCheckedAtEpochMs)

        dao.updateCheckMetrics(
            id = id,
            lastCheckedAtEpochMs = 99L,
            lastLowestCopper = 17L,
            lastMatchUnits = 4L,
            soldEstimateUnits = 1.5,
            soldSource = "DAILY_RATE",
            soldLabel = "1 sold",
            snapshotAsOf = "snap-2",
            snapshotComplete = true,
        )
        val afterMetrics = dao.find(2589, 18)!!
        assertEquals("cached-lots", afterMetrics.snapshotJson)
        assertEquals("snap-2", afterMetrics.snapshotAsOf)
        assertEquals(17L, afterMetrics.lastLowestCopper)
        assertNull(afterMetrics.lastError)
        db.close()
    }

    @Test
    fun quotesForItemsReturnsOnlyTheRequestedIds() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        db.professionDao().saveQuotes(
            listOf(
                ProfessionQuoteEntity(18, 2589, 18, 20, 21, 22, "snap", 1L),
                ProfessionQuoteEntity(18, 2318, 75, 80, 81, 82, "snap", 1L),
                ProfessionQuoteEntity(19, 2589, 19, 20, 21, 22, "snap", 1L),
            ),
        )
        db.catalogDao().saveQuotes(
            listOf(
                CatalogQuoteEntity(18, 2589, 18, 20, 100, "snap", 1L),
                CatalogQuoteEntity(18, 2318, 75, 80, 40, "snap", 1L),
                CatalogQuoteEntity(18, 14047, 488, 500, 10, "snap", 1L),
            ),
        )
        val profession = db.professionDao().quotesForItems(18, listOf(2589L, 2318L))
        assertEquals(setOf(2589L, 2318L), profession.map { it.itemId }.toSet())
        val catalog = db.catalogDao().quotesForItems(18, listOf(14047L))
        assertEquals(listOf(14047L), catalog.map { it.itemId })
        db.close()
    }
}
