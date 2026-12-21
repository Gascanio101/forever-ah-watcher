package dev.gabs.foreverahwatcher

import dev.gabs.foreverahwatcher.domain.CraftSourceType
import dev.gabs.foreverahwatcher.domain.CraftTap
import dev.gabs.foreverahwatcher.domain.ProfessionCraft
import dev.gabs.foreverahwatcher.domain.craftOpensItemDetail
import dev.gabs.foreverahwatcher.domain.craftTap
import dev.gabs.foreverahwatcher.domain.unlistedItemMessage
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
        assertTrue(tap is CraftTap.SpellInfo)
        assertEquals(7426L, (tap as CraftTap.SpellInfo).spellId)
        assertFalse(craftOpensItemDetail(enchant))
    }

    @Test
    fun craftsWithoutAnItemOrSpellKeepTheExternalLink() {
        val quest = craft(
            "Clamlette Surprise (Artisan Unlock)",
            itemId = null,
            spellId = null,
            url = "https://www.wowhead.com/classic/quest=6610",
        )
        assertTrue(craftTap(quest) is CraftTap.External)
        assertEquals(
            "Not listed in this house right now. Bind-on-pickup crafts and unused items often have no auction history.",
            unlistedItemMessage(null, historyEmpty = true),
        )
        assertEquals("Not listed in this house right now.", unlistedItemMessage(null, historyEmpty = false))
        assertEquals(null, unlistedItemMessage(140, historyEmpty = false))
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
}
