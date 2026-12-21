package dev.gabs.foreverahwatcher

import dev.gabs.foreverahwatcher.data.parseProfessionCatalog
import dev.gabs.foreverahwatcher.domain.CraftSourceType
import dev.gabs.foreverahwatcher.domain.CraftTap
import dev.gabs.foreverahwatcher.domain.ProfessionCraft
import dev.gabs.foreverahwatcher.domain.craftHasInAppView
import dev.gabs.foreverahwatcher.domain.craftOpensItemDetail
import dev.gabs.foreverahwatcher.domain.craftTap
import dev.gabs.foreverahwatcher.domain.unlistedItemMessage
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CraftNavigationTest {
    @Test
    fun craftedItemsWithAnItemIdOpenInAppDetail() {
        val rod = craft("Runed Copper Rod", itemId = 6218, spellId = 7421, url = "https://www.wowhead.com/classic/item=6218")
        val tap = craftTap(rod)
        assertTrue(tap is CraftTap.ItemDetail)
        assertEquals(6218L, (tap as CraftTap.ItemDetail).itemId)
        assertTrue(craftOpensItemDetail(rod))
    }

    @Test
    fun spellOnlyEnchantsStayInAppWithWowheadAsASecondaryLink() {
        val enchant = craft(
            "Enchant Chest - Minor Absorption",
            itemId = null,
            spellId = 7426,
            url = "https://www.wowhead.com/classic/spell=7426",
        )
        val tap = craftTap(enchant)
        assertTrue(tap is CraftTap.CraftInfo)
        assertEquals(7426L, (tap as CraftTap.CraftInfo).spellId)
        assertTrue(tap.spellOnly)
        assertFalse(craftOpensItemDetail(enchant))
        assertTrue(craftHasInAppView(enchant))
    }

    @Test
    fun dustToMotesOpensStrangeDustAndClamletteOpensAnInAppDialog() {
        val dust = craft(
            "Dust to Motes",
            itemId = null,
            spellId = null,
            url = "https://www.wowhead.com/classic/item=10940",
        )
        val dustTap = craftTap(dust)
        assertTrue(dustTap is CraftTap.ItemDetail)
        assertEquals(10940L, (dustTap as CraftTap.ItemDetail).itemId)

        val clamlette = craft(
            "Clamlette Surprise (Artisan Unlock)",
            itemId = null,
            spellId = null,
            url = "https://www.wowhead.com/classic/quest=6610",
        )
        val clamTap = craftTap(clamlette)
        assertTrue(clamTap is CraftTap.CraftInfo)
        assertFalse((clamTap as CraftTap.CraftInfo).spellOnly)
        assertEquals(
            "Not listed in this house right now. Bind-on-pickup crafts and unused items often have no auction history.",
            unlistedItemMessage(null, historyEmpty = true),
        )
        assertEquals("Not listed in this house right now.", unlistedItemMessage(null, historyEmpty = false))
        assertEquals(null, unlistedItemMessage(140, historyEmpty = false))
    }

    @Test
    fun everyBundledCraftHasAnInAppViewAndAWowheadLink() {
        val crafts = parseProfessionCatalog(catalogJson()).flatMap { profession ->
            profession.brackets.flatMap { it.crafts }
        }
        assertEquals(156, crafts.size)
        crafts.forEach { craft ->
            assertTrue("${craft.name} is missing an in-app view", craftHasInAppView(craft))
            assertTrue("${craft.name} is missing Wowhead", craft.wowheadUrl.startsWith("https://www.wowhead.com/"))
        }
        assertEquals(22, crafts.count { craftTap(it) is CraftTap.CraftInfo && (craftTap(it) as CraftTap.CraftInfo).spellOnly })
        assertEquals(1, crafts.count { it.name.startsWith("Clamlette") && craftTap(it) is CraftTap.CraftInfo })
        assertEquals(10940L, (craftTap(crafts.first { it.name == "Dust to Motes" }) as CraftTap.ItemDetail).itemId)
    }

    private fun craft(name: String, itemId: Long?, spellId: Long?, url: String) = ProfessionCraft(
        skillRange = "1–50",
        name = name,
        quantity = 1,
        itemId = itemId,
        spellId = spellId,
        wowheadUrl = url,
        matsSummary = "1 Strange Dust",
        sourceType = CraftSourceType.TRAINER,
    )

    private fun catalogJson(): String {
        val dirs = listOf(File("src/main/assets"), File("app/src/main/assets"))
        val file = dirs.map { File(it, "professions-1-300.json") }.firstOrNull { it.isFile }
            ?: error("profession catalog not found from ${File(".").absolutePath}")
        return file.readText()
    }
}
