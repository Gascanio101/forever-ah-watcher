package dev.gabs.foreverahwatcher

import dev.gabs.foreverahwatcher.domain.CategoryBook
import dev.gabs.foreverahwatcher.domain.DetailFetch
import dev.gabs.foreverahwatcher.domain.FAVOURITES_CATEGORY_ID
import dev.gabs.foreverahwatcher.domain.FAVOURITES_CATEGORY_NAME
import dev.gabs.foreverahwatcher.domain.ItemMemoryCache
import dev.gabs.foreverahwatcher.domain.MARKET_ID_CHUNK
import dev.gabs.foreverahwatcher.domain.chunkItemIds
import dev.gabs.foreverahwatcher.domain.cleanCategoryName
import dev.gabs.foreverahwatcher.domain.fetchesWhenOpeningDetail
import dev.gabs.foreverahwatcher.domain.marketRequestCount
import dev.gabs.foreverahwatcher.domain.needsAuctionDetail
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CategoryAndCacheTest {
    @Test
    fun favouritesIsBuiltInAndCustomCategoriesCanBeRenamedAndDeleted() {
        val book = CategoryBook()
        assertEquals(FAVOURITES_CATEGORY_NAME, book.all().single().name)
        assertTrue(book.all().single().builtIn)
        assertNull(book.create("   "))
        assertNull(book.create("Favourites"))
        val trading = book.create("  Trading   opportunities ")
        assertEquals("Trading opportunities", trading?.name)
        assertNull(book.create("trading opportunities"))
        assertTrue(book.rename(trading!!.id, "Crafting necessities"))
        assertEquals("Crafting necessities", book.all().first { it.id == trading.id }.name)
        assertFalse(book.rename(FAVOURITES_CATEGORY_ID, "Starred"))
        book.assign(9, trading.id)
        assertEquals(trading.id, book.categoryOf(9))
        assertFalse(book.delete(FAVOURITES_CATEGORY_ID))
        assertTrue(book.delete(trading.id))
        assertEquals(FAVOURITES_CATEGORY_ID, book.categoryOf(9))
        assertEquals(listOf(FAVOURITES_CATEGORY_NAME), book.all().map { it.name })
        assertEquals("A", cleanCategoryName(" A "))
        assertNull(cleanCategoryName("x".repeat(33)))
    }

    @Test
    fun openingDetailPreloadsHistoryAndCacheHonoursTtlAndSnapshot() {
        assertTrue(fetchesWhenOpeningDetail().contains(DetailFetch.HISTORY))
        assertEquals(
            listOf(DetailFetch.LATEST, DetailFetch.STATS, DetailFetch.INSIGHTS, DetailFetch.HISTORY),
            fetchesWhenOpeningDetail(),
        )
        var now = 1_000L
        val cache = ItemMemoryCache<String, String>(ttlMs = 100, clock = { now })
        cache.put("18:2589", "linen", "snap-1")
        assertEquals("linen", cache.get("18:2589", "snap-1"))
        assertNull(cache.get("18:2589", "snap-2"))
        cache.put("18:2589", "linen", "snap-1")
        now = 1_200L
        assertEquals("linen", cache.get("18:2589", "snap-1"))
        cache.put("18:2589", "linen", null)
        now = 1_400L
        assertNull(cache.get("18:2589"))
    }

    @Test
    fun watchlistRefreshChunksIdsAndFetchesAuctionsOnlyAtTarget() {
        assertEquals(40, MARKET_ID_CHUNK)
        assertEquals(0, marketRequestCount(0))
        assertEquals(1, marketRequestCount(1))
        assertEquals(1, marketRequestCount(40))
        assertEquals(2, marketRequestCount(41))
        assertEquals(listOf(listOf(1L, 2L), listOf(3L)), chunkItemIds(listOf(1, 2, 2, 3), size = 2))
        assertTrue(needsAuctionDetail(enabled = true, meetsTarget = true))
        assertFalse(needsAuctionDetail(enabled = true, meetsTarget = false))
        assertFalse(needsAuctionDetail(enabled = false, meetsTarget = true))
    }
}
