package dev.gabs.foreverahwatcher

import dev.gabs.foreverahwatcher.data.parseProfessionCatalog
import dev.gabs.foreverahwatcher.data.parseTrainerCatalog
import dev.gabs.foreverahwatcher.domain.CRAFTING_PROFESSION_IDS
import dev.gabs.foreverahwatcher.domain.DEFAULT_CRAFTING_PROFESSION_ID
import dev.gabs.foreverahwatcher.domain.DEFAULT_GATHERING_PROFESSION_ID
import dev.gabs.foreverahwatcher.domain.GATHERING_PROFESSION_IDS
import dev.gabs.foreverahwatcher.domain.HouseFaction
import dev.gabs.foreverahwatcher.domain.PRIMARY_CRAFTING_IDS
import dev.gabs.foreverahwatcher.domain.Profession
import dev.gabs.foreverahwatcher.domain.ProfessionGroup
import dev.gabs.foreverahwatcher.domain.ProfessionSection
import dev.gabs.foreverahwatcher.domain.SECONDARY_PROFESSION_IDS
import dev.gabs.foreverahwatcher.domain.UnlockKind
import dev.gabs.foreverahwatcher.domain.craftingChoices
import dev.gabs.foreverahwatcher.domain.defaultCraftingProfessionId
import dev.gabs.foreverahwatcher.domain.gatheringChoices
import dev.gabs.foreverahwatcher.domain.gatheringFaction
import dev.gabs.foreverahwatcher.domain.gatheringUnlocks
import dev.gabs.foreverahwatcher.domain.groupedCraftingChoices
import dev.gabs.foreverahwatcher.domain.inferUnlockKind
import dev.gabs.foreverahwatcher.domain.professionGroup
import dev.gabs.foreverahwatcher.domain.trainerUnlock
import dev.gabs.foreverahwatcher.domain.unlockKindLabel
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfessionGroupsTest {
    @Test
    fun craftingDropdownGroupsPrimaryAndSecondaryProfessions() {
        val catalog = parseProfessionCatalog(catalogJson())
        val (primary, secondary) = groupedCraftingChoices(catalog)
        assertEquals(PRIMARY_CRAFTING_IDS, primary.map { it.id })
        assertEquals(SECONDARY_PROFESSION_IDS, secondary.map { it.id })
        assertEquals(8, craftingChoices(catalog).size)
        assertEquals(ProfessionGroup.PRIMARY_CRAFTING, professionGroup("alchemy"))
        assertEquals(ProfessionGroup.SECONDARY, professionGroup("first_aid"))
        assertEquals(ProfessionGroup.GATHERING, professionGroup("fishing"))
        assertTrue(primary.first { it.id == "alchemy" }.isNew)
        assertTrue(secondary.all { it.isNew })
        assertEquals("Alchemy", primary.first().name)
        assertTrue(primary.first().subtitle.contains("elixirs"))
        assertEquals(DEFAULT_CRAFTING_PROFESSION_ID, defaultCraftingProfessionId(catalog))
        assertEquals("enchanting", defaultCraftingProfessionId(listOf(Profession("enchanting", "Enchanting", "", emptyList()))))
    }

    @Test
    fun gatheringTabListsFourProfessionsAndDefaultsFactionFromTheHouse() {
        assertEquals(listOf("herbalism", "mining", "skinning", "fishing"), GATHERING_PROFESSION_IDS)
        assertEquals(GATHERING_PROFESSION_IDS, gatheringChoices().map { it.id })
        assertEquals("First Aid", craftingChoices(parseProfessionCatalog(catalogJson())).first { it.id == "first_aid" }.name)
        assertEquals(DEFAULT_GATHERING_PROFESSION_ID, gatheringChoices().first().id)
        assertEquals(ProfessionSection.CRAFTING, ProfessionSection.entries.first())
        assertEquals(HouseFaction.ALLIANCE, gatheringFaction(HouseFaction.ALLIANCE, null))
        assertEquals(HouseFaction.HORDE, gatheringFaction(HouseFaction.HORDE, null))
        assertEquals(HouseFaction.ALLIANCE, gatheringFaction(HouseFaction.NEUTRAL, null))
        assertEquals(HouseFaction.HORDE, gatheringFaction(HouseFaction.ALLIANCE, HouseFaction.HORDE))
        assertEquals(8, CRAFTING_PROFESSION_IDS.size)
    }

    @Test
    fun gatheringTrainersCoverJourneymanExpertAndArtisanWithUnlockKinds() {
        val trainers = parseTrainerCatalog(trainerJson())
        GATHERING_PROFESSION_IDS.forEach { professionId ->
            val unlocks = gatheringUnlocks(trainers, professionId)
            assertEquals(listOf("75-150", "150-225", "225-300"), unlocks.map { it.bracketId })
        }
        val fishingExpert = trainerUnlock(trainers, "fishing", "150-225")!!.both!!
        assertEquals("Old Man Heming", fishingExpert.npcName)
        assertEquals(UnlockKind.VENDOR_BOOK, fishingExpert.kind)
        assertEquals("VENDOR BOOK", unlockKindLabel(fishingExpert.kind))
        val fishingArtisan = trainerUnlock(trainers, "fishing", "225-300")!!.both!!
        assertEquals("Nat Pagle", fishingArtisan.npcName)
        assertEquals(UnlockKind.QUEST, fishingArtisan.kind)
        val cookingExpert = trainerUnlock(trainers, "cooking", "150-225")!!.alliance!!
        assertEquals(UnlockKind.VENDOR_BOOK, cookingExpert.kind)
        val firstAidArtisan = trainerUnlock(trainers, "first_aid", "225-300")!!.horde!!
        assertEquals(UnlockKind.QUEST, firstAidArtisan.kind)
        val herbalism = trainerUnlock(trainers, "herbalism", "75-150")!!.alliance!!
        assertEquals(UnlockKind.TRAINER, herbalism.kind)
        assertEquals(UnlockKind.QUEST, inferUnlockKind("Gadgetzan Inn (Quest — Clamlette Surprise)", null))
        assertEquals(UnlockKind.VENDOR_BOOK, inferUnlockKind("Vendor — Expert Cookbook", "Book is BoE"))
        assertEquals(UnlockKind.TRAINER, inferUnlockKind("Trade District", null))
    }

    private fun catalogJson(): String {
        val dirs = listOf(File("src/main/assets"), File("app/src/main/assets"))
        val file = dirs.map { File(it, "professions-1-300.json") }.firstOrNull { it.isFile }
            ?: error("profession catalog not found from ${File(".").absolutePath}")
        return file.readText()
    }

    private fun trainerJson(): String {
        val dirs = listOf(File("src/main/assets"), File("app/src/main/assets"))
        val file = dirs.map { File(it, "profession-trainers.json") }.firstOrNull { it.isFile }
            ?: error("trainer catalog not found from ${File(".").absolutePath}")
        return file.readText()
    }
}
