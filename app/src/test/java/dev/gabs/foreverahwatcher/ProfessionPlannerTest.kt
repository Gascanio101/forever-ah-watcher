package dev.gabs.foreverahwatcher

import dev.gabs.foreverahwatcher.data.parseProfessionCatalog
import dev.gabs.foreverahwatcher.domain.BuyVerdict
import dev.gabs.foreverahwatcher.domain.MatBadge
import dev.gabs.foreverahwatcher.domain.MatSource
import dev.gabs.foreverahwatcher.domain.MedianWindow
import dev.gabs.foreverahwatcher.domain.PriceBand
import dev.gabs.foreverahwatcher.domain.Profession
import dev.gabs.foreverahwatcher.domain.ProfessionBracket
import dev.gabs.foreverahwatcher.domain.ProfessionFilter
import dev.gabs.foreverahwatcher.domain.ProfessionMat
import dev.gabs.foreverahwatcher.domain.ProfessionQuote
import dev.gabs.foreverahwatcher.domain.bracketVerdictLabel
import dev.gabs.foreverahwatcher.domain.buyNowCount
import dev.gabs.foreverahwatcher.domain.filterBracketMats
import dev.gabs.foreverahwatcher.domain.ownedKey
import dev.gabs.foreverahwatcher.domain.planProfession
import dev.gabs.foreverahwatcher.domain.professionAhIds
import dev.gabs.foreverahwatcher.domain.savingsLabel
import dev.gabs.foreverahwatcher.domain.verdictFor
import dev.gabs.foreverahwatcher.domain.verdictLabel
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfessionPlannerTest {
    @Test
    fun bundledCatalogKeepsVerifiedGuidesAndCraftedOutputsForAllEightProfessions() {
        val catalog = parseProfessionCatalog(catalogJson())
        assertEquals(
            listOf("enchanting", "tailoring", "leatherworking", "alchemy", "blacksmithing", "engineering", "cooking", "first_aid"),
            catalog.map { it.id },
        )
        catalog.forEach { profession ->
            assertEquals(listOf("1-75", "75-150", "150-225", "225-300"), profession.brackets.map { it.id })
            assertTrue(profession.notes.isNotBlank())
            profession.brackets.forEach { bracket ->
                assertTrue("${profession.id} ${bracket.id} has no materials", bracket.mats.isNotEmpty())
                bracket.outputs.forEach { output ->
                    assertTrue(output.itemId > 0L)
                    assertTrue(output.name.isNotBlank())
                    assertTrue(output.quantity > 0)
                    assertTrue(output.vendorSellCopper >= 0L)
                }
            }
        }
        val enchanting = catalog.first { it.id == "enchanting" }
        val dust = enchanting.brackets.first().mats.first()
        assertEquals(10940L, dust.itemId)
        assertEquals("Strange Dust", dust.name)
        assertEquals(34, dust.quantity)
        assertEquals(MatSource.AH, dust.source)
        val rod = enchanting.brackets.first().mats.first { it.itemId == 6217L }
        assertEquals(MatSource.VENDOR, rod.source)
        assertEquals(124L, rod.vendorCopper)
        val wand = enchanting.brackets.first().outputs.single()
        assertEquals(11287L, wand.itemId)
        assertEquals("Lesser Magic Wand", wand.name)
        assertEquals(5, wand.quantity)
        assertEquals(110L, wand.vendorSellCopper)
        assertTrue(enchanting.brackets.drop(1).all { it.outputs.isEmpty() })
        val runecloth = catalog.first { it.id == "tailoring" }.brackets.last().mats.first { it.itemId == 14047L }
        assertEquals(1550, runecloth.quantity)
        val salt = catalog.first { it.id == "leatherworking" }.brackets.first().mats.first { it.itemId == 4289L }
        assertEquals(50L, salt.vendorCopper)
        val silverleaf = catalog.first { it.id == "alchemy" }.brackets.first().mats.first { it.itemId == 765L }
        assertEquals(55, silverleaf.quantity)
        assertTrue(professionAhIds(enchanting).contains(11287L))
        assertTrue(professionAhIds(catalog.first { it.id == "alchemy" }).isNotEmpty())
        catalog.forEach { profession ->
            assertTrue(professionAhIds(profession).isNotEmpty())
        }
    }

    @Test
    fun remainingCostDropsOwnedMaterialsAndReportsSavingsAgainstTheMedian() {
        val profession = sampleProfession()
        val quotes = mapOf(
            1L to quote(1, min = 100, median = 200),
            2L to quote(2, min = 50, median = 40),
        )
        val open = planProfession(profession, emptySet(), quotes, MedianWindow.DAYS_7)
        // 2 * 100 + 4 * 50 + vendor 10 * 3
        assertEquals(430L, open.remainingCopper)
        // 2 * 200 + 4 * 40 + vendor 30
        assertEquals(590L, open.medianRemainingCopper)
        assertEquals(160L, open.savingsCopper)
        assertEquals("Save ~1s 60c vs 7d median", savingsLabel(open.savingsCopper, "7d"))

        val owned = setOf(ownedKey("sample", "1-75", 1))
        val remaining = planProfession(profession, owned, quotes, MedianWindow.DAYS_7)
        assertEquals(230L, remaining.remainingCopper)
        assertEquals(190L, remaining.medianRemainingCopper)
        assertEquals(-40L, remaining.savingsCopper)
        assertEquals("~40c over 7d median", savingsLabel(remaining.savingsCopper, "7d"))
        assertEquals(1, remaining.ownedCount)
        assertEquals(3, remaining.matCount)
    }

    @Test
    fun bracketVerdictsFollowBuyNowBuyDipsAndWait() {
        assertEquals(BuyVerdict.WAIT, verdictFor(buyCount = 0, pricedCount = 3))
        assertEquals(BuyVerdict.WAIT, verdictFor(buyCount = 0, pricedCount = 0))
        assertEquals(BuyVerdict.BUY_NOW, verdictFor(buyCount = 3, pricedCount = 3))
        assertEquals(BuyVerdict.BUY_DIPS, verdictFor(buyCount = 1, pricedCount = 3))
        assertEquals("BUY NOW", bracketVerdictLabel(BuyVerdict.BUY_NOW))
        assertEquals("BUY DIPS", bracketVerdictLabel(BuyVerdict.BUY_DIPS))
        assertEquals("WAIT", bracketVerdictLabel(BuyVerdict.WAIT))
        assertEquals("BUY DIPS · 2 CHEAP", verdictLabel(BuyVerdict.BUY_DIPS, 2))

        val profession = sampleProfession()
        val cheap = planProfession(
            profession,
            emptySet(),
            mapOf(1L to quote(1, 50, 100), 2L to quote(2, 20, 40)),
            MedianWindow.DAYS_7,
        )
        assertEquals(BuyVerdict.BUY_NOW, cheap.verdict)
        assertEquals(BuyVerdict.BUY_NOW, cheap.brackets.first().verdict)

        val mixed = planProfession(
            profession,
            emptySet(),
            mapOf(1L to quote(1, 50, 100), 2L to quote(2, 80, 40)),
            MedianWindow.DAYS_7,
        )
        assertEquals(BuyVerdict.BUY_DIPS, mixed.verdict)
        assertEquals(1, mixed.cheapCount)

        val high = planProfession(
            profession,
            emptySet(),
            mapOf(1L to quote(1, 150, 100), 2L to quote(2, 80, 40)),
            MedianWindow.DAYS_7,
        )
        assertEquals(BuyVerdict.WAIT, high.verdict)
    }

    @Test
    fun bestDipsRankTheCheapestUnownedAuctionMats() {
        val profession = Profession(
            id = "sample",
            name = "Sample",
            notes = "",
            brackets = listOf(
                ProfessionBracket(
                    id = "1-75",
                    tier = "Apprentice",
                    range = "1–75",
                    mats = listOf(
                        ah(1, "Alpha", 1),
                        ah(2, "Bravo", 1),
                        ah(3, "Charlie", 1),
                        ah(4, "Delta", 1),
                        vendor(5, "Vendor Dust", 1, 10),
                    ),
                ),
                ProfessionBracket(
                    id = "75-150",
                    tier = "Journeyman",
                    range = "75–150",
                    mats = listOf(ah(1, "Alpha", 2)),
                ),
            ),
        )
        val quotes = mapOf(
            1L to quote(1, 40, 100),
            2L to quote(2, 70, 100),
            3L to quote(3, 85, 100),
            4L to quote(4, 120, 100),
        )
        val plan = planProfession(profession, emptySet(), quotes, MedianWindow.DAYS_7)
        assertEquals(listOf(1L, 2L, 3L), plan.bestDips.map { it.mat.itemId })
        assertEquals(PriceBand.OPPORTUNITY, plan.bestDips[0].band)
        assertEquals(PriceBand.CHEAP, plan.bestDips[1].band)
        assertEquals(PriceBand.CHEAP, plan.bestDips[2].band)

        val ownedAlpha = planProfession(
            profession,
            setOf(ownedKey("sample", "1-75", 1), ownedKey("sample", "75-150", 1)),
            quotes,
            MedianWindow.DAYS_7,
        )
        assertEquals(listOf(2L, 3L), ownedAlpha.bestDips.map { it.mat.itemId })
        assertFalse(ownedAlpha.bestDips.any { it.mat.itemId == 5L })
    }

    @Test
    fun buyNowFilterKeepsUnownedOpportunityAndCheapAuctionMats() {
        val profession = sampleProfession()
        val quotes = mapOf(
            1L to quote(1, 50, 100),
            2L to quote(2, 80, 40),
        )
        val plan = planProfession(profession, emptySet(), quotes, MedianWindow.DAYS_7)
        val buyNow = plan.brackets.flatMap { filterBracketMats(it, ProfessionFilter.BUY_NOW) }
        assertEquals(listOf(1L), buyNow.map { it.mat.itemId })
        assertEquals(MatBadge.BUY, buyNow.single().badge)
        assertEquals(1, buyNowCount(plan))

        val owned = planProfession(
            profession,
            setOf(ownedKey("sample", "1-75", 1)),
            quotes,
            MedianWindow.DAYS_7,
        )
        assertEquals(0, buyNowCount(owned))
        val remaining = owned.brackets.flatMap { filterBracketMats(it, ProfessionFilter.REMAINING) }
        assertEquals(listOf(2L, 9L), remaining.map { it.mat.itemId })
        assertTrue(remaining.none { it.owned })
    }

    private fun sampleProfession(): Profession {
        return Profession(
            id = "sample",
            name = "Sample",
            notes = "",
            brackets = listOf(
                ProfessionBracket(
                    id = "1-75",
                    tier = "Apprentice",
                    range = "1–75",
                    mats = listOf(
                        ah(1, "Strange Dust", 2),
                        ah(2, "Linen Cloth", 4),
                        vendor(9, "Copper Rod", 3, 10),
                    ),
                ),
            ),
        )
    }

    private fun ah(id: Long, name: String, quantity: Int) = ProfessionMat(
        itemId = id,
        name = name,
        quantity = quantity,
        source = MatSource.AH,
        vendorCopper = null,
        note = null,
    )

    private fun vendor(id: Long, name: String, quantity: Int, copper: Long) = ProfessionMat(
        itemId = id,
        name = name,
        quantity = quantity,
        source = MatSource.VENDOR,
        vendorCopper = copper,
        note = null,
    )

    private fun quote(id: Long, min: Long, median: Long) = ProfessionQuote(
        itemId = id,
        minUnit = min,
        median24 = median,
        median7d = median,
        median30d = median,
        snapshot = "2026-12-20T10:00:00Z",
    )

    private fun catalogJson(): String {
        val dirs = listOf(File("src/main/assets"), File("app/src/main/assets"))
        val file = dirs.map { File(it, "professions-1-300.json") }.firstOrNull { it.isFile }
            ?: error("profession catalog not found from ${File(".").absolutePath}")
        return file.readText()
    }
}
