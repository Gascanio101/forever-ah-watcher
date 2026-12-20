package dev.gabs.foreverahwatcher

import dev.gabs.foreverahwatcher.domain.COPPER_PER_GOLD
import dev.gabs.foreverahwatcher.domain.COPPER_PER_SILVER
import dev.gabs.foreverahwatcher.domain.formatCopper
import dev.gabs.foreverahwatcher.domain.splitCopper
import dev.gabs.foreverahwatcher.domain.toCopper
import org.junit.Assert.assertEquals
import org.junit.Test

class MoneyTest {
    @Test
    fun goldSilverCopperScale() {
        assertEquals(10_000L, COPPER_PER_GOLD)
        assertEquals(100L, COPPER_PER_SILVER)
        assertEquals(10_000L, toCopper(1, 0, 0))
        assertEquals(100L, toCopper(0, 1, 0))
        assertEquals(1L, toCopper(0, 0, 1))
        assertEquals(toCopper(1, 0, 0), toCopper(0, 100, 0))
        assertEquals(toCopper(0, 1, 0), toCopper(0, 0, 100))
    }

    @Test
    fun extraSilverAndCopperCarryIntoGold() {
        assertEquals(15_000L, toCopper(0, 150, 0))
        assertEquals(10_150L, toCopper(1, 0, 150))
        val parts = splitCopper(15_050L)
        assertEquals(1L, parts.gold)
        assertEquals(50L, parts.silver)
        assertEquals(50L, parts.copper)
    }

    @Test
    fun formatOmitsZeroDenominations() {
        assertEquals("0c", formatCopper(0))
        assertEquals("5c", formatCopper(5))
        assertEquals("1s", formatCopper(100))
        assertEquals("1s 50c", formatCopper(150))
        assertEquals("1g", formatCopper(10_000))
        assertEquals("1g 50c", formatCopper(10_050))
        assertEquals("1g 1s", formatCopper(10_100))
        assertEquals("1g 1s 50c", formatCopper(10_150))
        assertEquals("2g 1c", formatCopper(20_001))
        assertEquals("1,000g", formatCopper(10_000_000))
    }

    @Test
    fun negativePricesKeepASign() {
        assertEquals("-1s 50c", formatCopper(-150))
    }

    @Test
    fun splitRoundTrips() {
        val samples = longArrayOf(0, 1, 99, 100, 10_000, 12_345, 9_999_999)
        for (copper in samples) {
            val parts = splitCopper(copper)
            assertEquals(copper, toCopper(parts.gold, parts.silver, parts.copper))
        }
    }
}
