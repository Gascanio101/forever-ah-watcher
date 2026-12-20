package dev.gabs.foreverahwatcher

import dev.gabs.foreverahwatcher.domain.MatSource
import dev.gabs.foreverahwatcher.domain.MedianWindow
import dev.gabs.foreverahwatcher.domain.Profession
import dev.gabs.foreverahwatcher.domain.ProfessionBracket
import dev.gabs.foreverahwatcher.domain.ProfessionMat
import dev.gabs.foreverahwatcher.domain.ProfessionOutput
import dev.gabs.foreverahwatcher.domain.ProfessionQuote
import dev.gabs.foreverahwatcher.domain.ahNetUnitCopper
import dev.gabs.foreverahwatcher.domain.ahRecoveryCopper
import dev.gabs.foreverahwatcher.domain.cashBackFor
import dev.gabs.foreverahwatcher.domain.formatNetCost
import dev.gabs.foreverahwatcher.domain.formatRecoveryPercent
import dev.gabs.foreverahwatcher.domain.planProfession
import dev.gabs.foreverahwatcher.domain.recoveryPercent
import dev.gabs.foreverahwatcher.domain.vendorRecoveryCopper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfessionCashBackTest {
    @Test
    fun vendorCashBackSumsSellPriceTimesQuantity() {
        val outputs = listOf(
            output(1, "Elixir", 10, 25),
            output(2, "Potion", 4, 50),
        )
        assertEquals(450L, vendorRecoveryCopper(outputs))
    }

    @Test
    fun auctionCashBackUsesFivePercentCutAndNeverDropsBelowVendor() {
        assertEquals(95L, ahNetUnitCopper(vendorSellCopper = 10, ahMinBuyoutCopper = 100))
        assertEquals(80L, ahNetUnitCopper(vendorSellCopper = 80, ahMinBuyoutCopper = 50))
        assertEquals(40L, ahNetUnitCopper(vendorSellCopper = 40, ahMinBuyoutCopper = null))
        assertEquals(40L, ahNetUnitCopper(vendorSellCopper = 40, ahMinBuyoutCopper = 0))
        // 33 * 0.95 = 31.35, rounds to 31
        assertEquals(31L, ahNetUnitCopper(vendorSellCopper = 1, ahMinBuyoutCopper = 33))

        val outputs = listOf(output(7, "Wand", 5, 110))
        val quotes = mapOf(7L to quote(7, min = 200))
        // max(110, round(200 * 0.95)=190) * 5
        assertEquals(950L, ahRecoveryCopper(outputs, quotes))
        assertEquals(550L, ahRecoveryCopper(outputs, emptyMap()))
    }

    @Test
    fun percentagesAndNetCostStaySafeWhenCostOrOutputsAreZero() {
        assertNull(recoveryPercent(100, 0))
        assertNull(recoveryPercent(100, -5))
        assertEquals(50.0, recoveryPercent(50, 100)!!, 0.0001)
        assertEquals("—", formatRecoveryPercent(null))
        assertEquals("35%", formatRecoveryPercent(35.4))
        assertEquals("Profit +1g 5c", formatNetCost(-10_005))
        assertEquals("2g 3s", formatNetCost(20_300))

        val empty = cashBackFor(0, emptyList(), emptyMap())
        assertEquals(0L, empty.materialCostCopper)
        assertEquals(0L, empty.vendorRecoveryCopper)
        assertEquals(0L, empty.ahRecoveryCopper)
        assertEquals(0L, empty.ahNetCopper)
        assertNull(empty.vendorRecoveryPct)
        assertNull(empty.ahRecoveryPct)
        assertFalse(empty.ahProfit)

        val zeroOutput = cashBackFor(1_000, emptyList(), emptyMap())
        assertEquals(0L, zeroOutput.vendorRecoveryCopper)
        assertEquals(1_000L, zeroOutput.ahNetCopper)
        assertEquals(0.0, zeroOutput.ahRecoveryPct!!, 0.0001)

        val profit = cashBackFor(100, listOf(output(1, "Shirt", 2, 80)), emptyMap())
        assertEquals(160L, profit.vendorRecoveryCopper)
        assertEquals(-60L, profit.vendorNetCopper)
        assertTrue(profit.vendorProfit)
        assertEquals("Profit +60c", formatNetCost(profit.vendorNetCopper))
    }

    @Test
    fun plannerAttachesBracketAndProfessionCashBackFromLiveQuotes() {
        val profession = Profession(
            id = "alchemy",
            name = "Alchemy",
            notes = "",
            brackets = listOf(
                ProfessionBracket(
                    id = "1-75",
                    tier = "Apprentice",
                    range = "1–75",
                    mats = listOf(
                        ProfessionMat(765, "Silverleaf", 2, MatSource.AH, null, null),
                        ProfessionMat(3371, "Empty Vial", 2, MatSource.VENDOR, 20, null),
                    ),
                    outputs = listOf(output(2454, "Elixir of Lion's Strength", 2, 15)),
                ),
                ProfessionBracket(
                    id = "75-150",
                    tier = "Journeyman",
                    range = "75–150",
                    mats = listOf(ProfessionMat(765, "Silverleaf", 1, MatSource.AH, null, null)),
                    outputs = emptyList(),
                ),
            ),
        )
        val quotes = mapOf(
            765L to quote(765, min = 100),
            2454L to quote(2454, min = 40),
        )
        val plan = planProfession(profession, emptySet(), quotes, MedianWindow.DAYS_7)
        // mats: 2*100 + 2*20 + 1*100 = 340
        assertEquals(340L, plan.remainingCopper)
        assertEquals(340L, plan.cashBack.materialCostCopper)
        assertEquals(30L, plan.cashBack.vendorRecoveryCopper)
        // max(15, round(40*0.95)=38) * 2 = 76
        assertEquals(76L, plan.cashBack.ahRecoveryCopper)
        assertEquals(264L, plan.cashBack.ahNetCopper)
        assertEquals(30.0 / 340.0 * 100.0, plan.cashBack.vendorRecoveryPct!!, 0.0001)

        val apprentice = plan.brackets.first().cashBack
        assertEquals(240L, apprentice.materialCostCopper)
        assertEquals(76L, apprentice.ahRecoveryCopper)
        val journeyman = plan.brackets.last().cashBack
        assertEquals(100L, journeyman.materialCostCopper)
        assertEquals(0L, journeyman.ahRecoveryCopper)
        assertEquals(0.0, journeyman.ahRecoveryPct!!, 0.0001)
    }

    private fun output(id: Long, name: String, quantity: Int, vendor: Long) = ProfessionOutput(
        itemId = id,
        name = name,
        quantity = quantity,
        vendorSellCopper = vendor,
    )

    private fun quote(id: Long, min: Long) = ProfessionQuote(
        itemId = id,
        minUnit = min,
        median24 = min,
        median7d = min,
        median30d = min,
        snapshot = "2026-12-20T10:00:00Z",
    )
}
