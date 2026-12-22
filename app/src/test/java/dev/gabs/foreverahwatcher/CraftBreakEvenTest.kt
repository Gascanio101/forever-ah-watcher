package dev.gabs.foreverahwatcher

import dev.gabs.foreverahwatcher.domain.CatalogMarketQuote
import dev.gabs.foreverahwatcher.domain.CraftMat
import dev.gabs.foreverahwatcher.domain.CraftRecipe
import dev.gabs.foreverahwatcher.domain.MarginStepMode
import dev.gabs.foreverahwatcher.domain.MatSource
import dev.gabs.foreverahwatcher.domain.SellTarget
import dev.gabs.foreverahwatcher.domain.ahNetRevenueCopper
import dev.gabs.foreverahwatcher.domain.copperPerUnit
import dev.gabs.foreverahwatcher.domain.CraftSellFilter
import dev.gabs.foreverahwatcher.domain.MoverFilter
import dev.gabs.foreverahwatcher.domain.craftBreakEven
import dev.gabs.foreverahwatcher.domain.rankCraftFlips
import dev.gabs.foreverahwatcher.domain.rankTopMovers
import dev.gabs.foreverahwatcher.domain.stepBudgetCopper
import dev.gabs.foreverahwatcher.domain.topN
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CraftBreakEvenTest {
    private val runeclothBolt = CraftRecipe(
        itemId = 14048,
        name = "Bolt of Runecloth",
        professionId = "tailoring",
        professionName = "Tailoring",
        matsSummary = "5 Runecloth",
        vendorSellCopper = 2000,
        mats = listOf(CraftMat(14047, "Runecloth", 5, MatSource.AH)),
    )

    private val linenShirt = CraftRecipe(
        itemId = 2576,
        name = "White Linen Shirt",
        professionId = "tailoring",
        professionName = "Tailoring",
        matsSummary = "1 Bolt of Linen Cloth + 1 Coarse Thread + 1 Bleach",
        vendorSellCopper = 75,
        mats = listOf(
            CraftMat(2996, "Bolt of Linen Cloth", 1, MatSource.AH),
            CraftMat(2320, "Coarse Thread", 1, MatSource.VENDOR, 10),
            CraftMat(2324, "Bleach", 1, MatSource.VENDOR, 25),
        ),
    )

    @Test
    fun fivePercentStepsMatchTheFiveSilverExample() {
        val quotes = mapOf(
            14048L to quote(14048, "Bolt of Runecloth", 527, 540),
            14047L to quote(14047, "Runecloth", 100, 110),
        )
        // Force a 5s 00c break-even by using Vendor 5s on a 1-qty craft.
        val recipe = runeclothBolt.copy(
            vendorSellCopper = 500,
            mats = listOf(CraftMat(14047, "Runecloth", 1, MatSource.AH)),
        )
        val card = craftBreakEven(recipe, quotes, SellTarget.VENDOR, MarginStepMode.FIVE)!!
        assertEquals(500L, card.breakEvenPerUnitCopper)
        assertEquals(475L, card.steps[0].maxBuyPerUnitCopper)
        assertEquals(450L, card.steps[1].maxBuyPerUnitCopper)
        assertEquals(425L, card.steps[2].maxBuyPerUnitCopper)
        assertEquals(listOf(5, 10, 15), card.steps.map { it.stepPct })
    }

    @Test
    fun tenPercentStepsMatchTheFiveSilverExample() {
        val recipe = runeclothBolt.copy(
            vendorSellCopper = 500,
            mats = listOf(CraftMat(14047, "Runecloth", 1, MatSource.AH)),
        )
        val quotes = mapOf(14047L to quote(14047, "Runecloth", 100, 110))
        val card = craftBreakEven(recipe, quotes, SellTarget.VENDOR, MarginStepMode.TEN)!!
        assertEquals(listOf(10, 20, 30), card.steps.map { it.stepPct })
        assertEquals(450L, card.steps[0].maxBuyPerUnitCopper)
        assertEquals(400L, card.steps[1].maxBuyPerUnitCopper)
        assertEquals(350L, card.steps[2].maxBuyPerUnitCopper)
    }

    @Test
    fun ahCutRoundsBuyoutTimesNinetyFivePercent() {
        assertEquals(2613L, ahNetRevenueCopper(2751))
        val quotes = mapOf(
            14048L to quote(14048, "Bolt of Runecloth", 2751, 2800),
            14047L to quote(14047, "Runecloth", 488, 500),
        )
        val card = craftBreakEven(runeclothBolt, quotes, SellTarget.AH, MarginStepMode.FIVE)!!
        assertEquals(2613L, card.netRevenueCopper)
        assertEquals(2613L, card.breakEvenTotalCopper)
        assertEquals(copperPerUnit(2613, 5), card.breakEvenPerUnitCopper)
        assertEquals(stepBudgetCopper(2613, 5), card.steps[0].maxTotalMatCostCopper)
        assertEquals(stepBudgetCopper(2613, 10), card.steps[1].maxTotalMatCostCopper)
        assertEquals(stepBudgetCopper(2613, 15), card.steps[2].maxTotalMatCostCopper)
    }

    @Test
    fun vendorModeUsesNpcSellPriceWithZeroCut() {
        val quotes = mapOf(14047L to quote(14047, "Runecloth", 300, 320))
        val card = craftBreakEven(runeclothBolt, quotes, SellTarget.VENDOR, MarginStepMode.FIVE)!!
        assertEquals(2000L, card.netRevenueCopper)
        assertEquals(2000L, card.breakEvenTotalCopper)
        assertEquals(400L, card.breakEvenPerUnitCopper)
    }

    @Test
    fun fixedVendorReagentsAreSubtractedFromTheMatBudget() {
        val quotes = mapOf(
            2576L to quote(2576, "White Linen Shirt", 200, 210),
            2996L to quote(2996, "Bolt of Linen Cloth", 40, 45),
        )
        val card = craftBreakEven(linenShirt, quotes, SellTarget.VENDOR, MarginStepMode.FIVE)!!
        assertEquals(35L, card.vendorReagentCostCopper)
        assertEquals(40L, card.breakEvenTotalMatBudgetCopper)
        assertEquals(40L, card.breakEvenPerUnitCopper)
    }

    @Test
    fun liveTierHighlightingMarksBeatenStepsAndAboveBreakEven() {
        val cheap = mapOf(
            14048L to quote(14048, "Bolt of Runecloth", 2751, 2800),
            14047L to quote(14047, "Runecloth", 488, 500),
        )
        val beaten = craftBreakEven(runeclothBolt, cheap, SellTarget.AH, MarginStepMode.FIVE)!!
        assertFalse(beaten.liveAboveBreakEven)
        assertTrue(beaten.steps.first().beaten)
        assertTrue(beaten.banner.contains("below break-even"))
        assertTrue(beaten.banner.contains("+5%"))

        val expensive = cheap + (14047L to quote(14047, "Runecloth", 900, 500))
        val above = craftBreakEven(runeclothBolt, expensive, SellTarget.AH, MarginStepMode.FIVE)!!
        assertTrue(above.liveAboveBreakEven)
        assertTrue(above.steps.none { it.beaten })
        assertTrue(above.banner.contains("above break-even"))
    }

    @Test
    fun boundedTopNMatchesFullSortForCraftFlipsAndMovers() {
        val quotes = mapOf(
            14048L to quote(14048, "Bolt of Runecloth", 2751, 2800),
            14047L to quote(14047, "Runecloth", 488, 500),
            2576L to quote(2576, "White Linen Shirt", 200, 210),
            2996L to quote(2996, "Bolt of Linen Cloth", 40, 45),
        )
        val recipes = listOf(runeclothBolt, linenShirt)
        val flips = rankCraftFlips(recipes, quotes, CraftSellFilter.BEST, limit = 1)
        assertEquals(1, flips.size)
        assertEquals(1, flips.single().rank)
        val allFlips = rankCraftFlips(recipes, quotes, CraftSellFilter.BEST, limit = 10)
        assertEquals(allFlips.take(1).map { it.recipe.itemId }, flips.map { it.recipe.itemId })

        val movers = rankTopMovers(quotes.values.toList(), MoverFilter.ALL, limit = 1)
        val allMovers = rankTopMovers(quotes.values.toList(), MoverFilter.ALL, limit = 10)
        assertEquals(allMovers.take(1).map { it.quote.itemId }, movers.map { it.quote.itemId })
        assertEquals(
            allMovers.map { it.quote.itemId },
            topN(
                allMovers,
                allMovers.size,
                compareByDescending<dev.gabs.foreverahwatcher.domain.TopMover> { kotlin.math.abs(it.deltaPct) }
                    .thenByDescending { it.quote.quantity ?: 0L }
                    .thenBy { it.quote.name },
            ).map { it.quote.itemId },
        )
    }

    private fun quote(id: Long, name: String, min: Long, market: Long) = CatalogMarketQuote(
        itemId = id,
        name = name,
        minUnit = min,
        marketValue = market,
        quantity = 100,
    )
}
