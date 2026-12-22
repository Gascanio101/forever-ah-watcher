package dev.gabs.foreverahwatcher

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.gabs.foreverahwatcher.data.LocalMarketStore
import dev.gabs.foreverahwatcher.data.api.ForeverAhApi
import dev.gabs.foreverahwatcher.data.db.AppDatabase
import dev.gabs.foreverahwatcher.data.db.CatalogItemEntity
import dev.gabs.foreverahwatcher.data.db.CatalogQuoteEntity
import dev.gabs.foreverahwatcher.data.loadCraftRecipes
import dev.gabs.foreverahwatcher.domain.CatalogMarketQuote
import dev.gabs.foreverahwatcher.domain.CraftSellFilter
import dev.gabs.foreverahwatcher.domain.MoverFilter
import dev.gabs.foreverahwatcher.domain.rankCraftFlips
import dev.gabs.foreverahwatcher.domain.rankTopMovers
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
class ProfitFinderCatalogTest {
    @Test
    fun craftFlipsAndTopMoversReadOnlyTheLocalRoomCatalog() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        var networkCalls = 0
        val client = OkHttpClient.Builder()
            .addInterceptor {
                networkCalls += 1
                error("Profit Finder must not hit the network")
            }
            .build()
        val store = LocalMarketStore(dao = db.catalogDao(), api = ForeverAhApi(client))
        val recipes = loadCraftRecipes(context)
        assertTrue(recipes.any { it.itemId == 14048L && it.matsSummary.contains("Runecloth") })

        db.catalogDao().upsertItems(
            listOf(
                item(14047, "Runecloth"),
                item(14048, "Bolt of Runecloth"),
                item(2772, "Iron Ore"),
                item(3575, "Iron Bar"),
                item(13468, "Black Lotus"),
                item(8831, "Purple Lotus"),
                item(2589, "Linen Cloth"),
                item(2592, "Wool Cloth"),
                item(4306, "Silk Cloth"),
            ),
        )
        db.catalogDao().saveQuotes(
            listOf(
                quote(14047, 488, 500, 10_477),
                quote(14048, 2751, 2800, 400),
                quote(2772, 405, 430, 5_145),
                quote(3575, 548, 560, 2_000),
                quote(13468, 165, 400, 10_477),
                quote(8831, 738, 922, 300),
                quote(2589, 0, 20, 9_000),
                quote(2592, 1, 400, 8_000),
                quote(4306, 50, 80, 2),
            ),
        )

        val quotes = store.catalogQuoteMap(18)
        assertEquals(0, networkCalls)
        assertEquals(488L, quotes[14047L]?.minUnit)
        assertEquals(10_477L, quotes[14047L]?.quantity)

        val flips = rankCraftFlips(recipes, quotes, CraftSellFilter.AH)
        assertTrue(flips.isNotEmpty())
        assertEquals(0, networkCalls)
        val rune = flips.first { it.recipe.itemId == 14048L }
        assertEquals(2440L, rune.matCostCopper)
        assertEquals(2613L, rune.revenueCopper)
        assertEquals(173L, rune.netCopper)
        val iron = flips.first { it.recipe.itemId == 3575L }
        assertEquals(405L, iron.matCostCopper)
        assertTrue(flips.zipWithNext().all { (a, b) -> a.netCopper >= b.netCopper })

        val movers = rankTopMovers(quotes.values.toList(), MoverFilter.ALL)
        assertEquals(0, networkCalls)
        assertTrue(movers.any { it.quote.itemId == 13468L && it.drop })
        assertFalse(movers.any { it.quote.itemId == 2589L })
        assertFalse(movers.any { it.quote.itemId == 2592L })
        assertFalse(movers.any { it.quote.itemId == 4306L })
        val drops = rankTopMovers(quotes.values.toList(), MoverFilter.DROPS)
        assertTrue(drops.all { it.drop })
        val risers = rankTopMovers(
            listOf(
                CatalogMarketQuote(3575, "Iron Bar", 548, 427, 5_145),
                CatalogMarketQuote(2772, "Iron Ore", 405, 430, 5_145),
            ),
            MoverFilter.RISERS,
        )
        assertEquals(listOf(3575L), risers.map { it.quote.itemId })
        db.close()
    }

    private fun item(id: Long, name: String) = CatalogItemEntity(
        itemId = id,
        name = name,
        nameLower = name.lowercase(),
        quality = "COMMON",
        itemClass = "Trade Goods",
        itemSubclass = "Cloth",
        hasIcon = true,
    )

    private fun quote(id: Long, min: Long, market: Long, qty: Long) = CatalogQuoteEntity(
        houseKey = 18,
        itemId = id,
        minUnit = min,
        marketValue = market,
        quantity = qty,
        snapshot = "snap",
        fetchedAtEpochMs = 1L,
    )
}
