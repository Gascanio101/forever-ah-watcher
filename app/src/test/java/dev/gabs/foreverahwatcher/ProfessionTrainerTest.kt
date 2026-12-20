package dev.gabs.foreverahwatcher

import dev.gabs.foreverahwatcher.data.parseTrainerCatalog
import dev.gabs.foreverahwatcher.domain.House
import dev.gabs.foreverahwatcher.domain.HouseFaction
import dev.gabs.foreverahwatcher.domain.houseFaction
import dev.gabs.foreverahwatcher.domain.pinFraction
import dev.gabs.foreverahwatcher.domain.selectTrainerSpot
import dev.gabs.foreverahwatcher.domain.showsFactionToggle
import dev.gabs.foreverahwatcher.domain.trainerUnlock
import dev.gabs.foreverahwatcher.domain.unlockCaption
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfessionTrainerTest {
    private val trainers = parseTrainerCatalog(trainerJson())

    @Test
    fun everyProfessionUnlockHasAValidTrainerAndMap() {
        val professions = listOf(
            "enchanting", "tailoring", "leatherworking", "alchemy", "blacksmithing",
            "engineering", "cooking", "first_aid", "herbalism", "mining", "skinning", "fishing",
        )
        val brackets = listOf("75-150", "150-225", "225-300")
        assertEquals(36, trainers.size)
        professions.forEach { professionId ->
            brackets.forEach { bracketId ->
                val unlock = trainerUnlock(trainers, professionId, bracketId)
                assertNotNull("$professionId $bracketId missing", unlock)
                unlock!!
                assertTrue(unlock.thresholdLabel.startsWith("Unlock "))
                val spots = listOfNotNull(unlock.alliance, unlock.horde, unlock.both)
                assertTrue("$professionId $bracketId has no trainer", spots.isNotEmpty())
                if (unlock.both == null) {
                    assertNotNull(unlock.alliance)
                    assertNotNull(unlock.horde)
                }
                spots.forEach { spot ->
                    assertTrue(spot.npcName.isNotBlank())
                    assertTrue(spot.zone.isNotBlank())
                    assertTrue(spot.x in 0.0..100.0)
                    assertTrue(spot.y in 0.0..100.0)
                    assertTrue(spot.mapUrl.startsWith("https://wow.zamimg.com/images/wow/classic/maps/enus/normal/"))
                    assertTrue(spot.mapUrl.endsWith(".jpg"))
                }
            }
        }
        assertNull(trainerUnlock(trainers, "enchanting", "1-75"))
        val kitta = trainerUnlock(trainers, "enchanting", "150-225")!!.alliance!!
        assertEquals("Kitta Firewind", kitta.npcName)
        assertEquals(64.8, kitta.x, 0.0)
        assertEquals(70.4, kitta.y, 0.0)
        val annora = trainerUnlock(trainers, "enchanting", "225-300")!!.both!!
        assertEquals("Annora", annora.npcName)
        assertTrue(annora.note!!.contains("Uldaman"))
        assertEquals("Unlock Expert · lvl 150", unlockCaption("Unlock Expert (lvl 150)"))
    }

    @Test
    fun factionSelectionFollowsTheAuctionHouseAndAnnoraStaysShared() {
        val allianceHouse = house(110, "Alliance Auction House")
        val hordeHouse = house(113, "Horde Auction House")
        val blackwater = house(116, "Blackwater Auction House")
        val unified = house(0, "All Auction Houses", houseType = "unified")
        assertEquals(HouseFaction.ALLIANCE, houseFaction(allianceHouse))
        assertEquals(HouseFaction.HORDE, houseFaction(hordeHouse))
        assertEquals(HouseFaction.NEUTRAL, houseFaction(blackwater))
        assertEquals(HouseFaction.NEUTRAL, houseFaction(unified))
        assertEquals(HouseFaction.ALLIANCE, houseFaction(house(110, "聯盟拍賣場")))
        assertEquals(HouseFaction.HORDE, houseFaction(house(113, "호드 경매장")))

        val journeyman = trainerUnlock(trainers, "tailoring", "75-150")!!
        assertEquals("Sellandus", selectTrainerSpot(journeyman, HouseFaction.ALLIANCE)!!.npcName)
        assertEquals("Magar", selectTrainerSpot(journeyman, HouseFaction.HORDE)!!.npcName)
        assertEquals("Sellandus", selectTrainerSpot(journeyman, HouseFaction.NEUTRAL, HouseFaction.ALLIANCE)!!.npcName)
        assertEquals("Magar", selectTrainerSpot(journeyman, HouseFaction.NEUTRAL, HouseFaction.HORDE)!!.npcName)
        assertTrue(showsFactionToggle(journeyman, HouseFaction.NEUTRAL))
        assertFalse(showsFactionToggle(journeyman, HouseFaction.ALLIANCE))

        val artisan = trainerUnlock(trainers, "enchanting", "225-300")!!
        assertEquals("Annora", selectTrainerSpot(artisan, HouseFaction.ALLIANCE)!!.npcName)
        assertEquals("Annora", selectTrainerSpot(artisan, HouseFaction.HORDE)!!.npcName)
        assertEquals("Annora", selectTrainerSpot(artisan, HouseFaction.NEUTRAL, HouseFaction.HORDE)!!.npcName)
        assertFalse(showsFactionToggle(artisan, HouseFaction.NEUTRAL))
    }

    @Test
    fun pinCoordinatesNormalizeOntoTheMapImage() {
        assertEquals(0f, pinFraction(0.0), 0.0001f)
        assertEquals(1f, pinFraction(100.0), 0.0001f)
        assertEquals(0.648f, pinFraction(64.8), 0.0001f)
        assertEquals(0.704f, pinFraction(70.4), 0.0001f)
        assertEquals(0f, pinFraction(-4.0), 0.0001f)
        assertEquals(1f, pinFraction(140.0), 0.0001f)
        trainers.flatMap { listOfNotNull(it.alliance, it.horde, it.both) }.forEach { spot ->
            val x = pinFraction(spot.x)
            val y = pinFraction(spot.y)
            assertTrue(x in 0f..1f)
            assertTrue(y in 0f..1f)
            assertEquals(spot.x / 100.0, x.toDouble(), 0.0001)
            assertEquals(spot.y / 100.0, y.toDouble(), 0.0001)
        }
    }

    private fun house(houseId: Int, name: String, houseType: String = "real") = House(
        houseKey = houseId,
        region = "eu",
        rulesetId = 2,
        houseId = houseId,
        name = name,
        lastSnapshot = null,
        houseType = houseType,
    )

    private fun trainerJson(): String {
        val dirs = listOf(File("src/main/assets"), File("app/src/main/assets"))
        val file = dirs.map { File(it, "profession-trainers.json") }.firstOrNull { it.isFile }
            ?: error("trainer catalog not found from ${File(".").absolutePath}")
        return file.readText()
    }
}
