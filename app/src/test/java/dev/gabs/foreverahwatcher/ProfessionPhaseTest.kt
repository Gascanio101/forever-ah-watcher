package dev.gabs.foreverahwatcher

import dev.gabs.foreverahwatcher.domain.BracketProgress
import dev.gabs.foreverahwatcher.domain.DEFAULT_SKILL_LEVEL
import dev.gabs.foreverahwatcher.domain.MatSource
import dev.gabs.foreverahwatcher.domain.MedianWindow
import dev.gabs.foreverahwatcher.domain.PhaseScope
import dev.gabs.foreverahwatcher.domain.Profession
import dev.gabs.foreverahwatcher.domain.ProfessionBracket
import dev.gabs.foreverahwatcher.domain.ProfessionMat
import dev.gabs.foreverahwatcher.domain.ProfessionOutput
import dev.gabs.foreverahwatcher.domain.ProfessionQuote
import dev.gabs.foreverahwatcher.domain.ProfessionSkillLevels
import dev.gabs.foreverahwatcher.domain.bracketProgress
import dev.gabs.foreverahwatcher.domain.bracketRemainingFraction
import dev.gabs.foreverahwatcher.domain.cashBackForScope
import dev.gabs.foreverahwatcher.domain.clampSkillLevel
import dev.gabs.foreverahwatcher.domain.partialPhaseBadge
import dev.gabs.foreverahwatcher.domain.phasePillLabel
import dev.gabs.foreverahwatcher.domain.phaseScopeFor
import dev.gabs.foreverahwatcher.domain.planProfession
import dev.gabs.foreverahwatcher.domain.remainingRangeLabel
import dev.gabs.foreverahwatcher.domain.scaledQuantity
import dev.gabs.foreverahwatcher.domain.skillLevelPrefKey
import dev.gabs.foreverahwatcher.domain.skillPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfessionPhaseTest {
    @Test
    fun remainingFractionMatchesTheSkillBoundaries() {
        assertEquals(1.0, bracketRemainingFraction(1, 75, 0), 0.0001)
        assertEquals(1.0, bracketRemainingFraction(1, 75, 1), 0.0001)
        assertEquals((75 - 38) / 75.0, bracketRemainingFraction(1, 75, 38), 0.0001)
        assertEquals(0.0, bracketRemainingFraction(1, 75, 75), 0.0001)
        assertEquals(0.0, bracketRemainingFraction(1, 75, 110), 0.0001)
        assertEquals(0.0, bracketRemainingFraction(1, 75, 300), 0.0001)

        assertEquals(1.0, bracketRemainingFraction(75, 150, 1), 0.0001)
        assertEquals(1.0, bracketRemainingFraction(75, 150, 75), 0.0001)
        assertEquals((150 - 110) / 75.0, bracketRemainingFraction(75, 150, 110), 0.0001)
        assertEquals(0.0, bracketRemainingFraction(75, 150, 150), 0.0001)
        assertEquals(0.0, bracketRemainingFraction(75, 150, 225), 0.0001)

        assertEquals(1.0, bracketRemainingFraction(150, 225, 110), 0.0001)
        assertEquals(0.0, bracketRemainingFraction(150, 225, 225), 0.0001)
        assertEquals((225 - 150) / 75.0, bracketRemainingFraction(150, 225, 150), 0.0001)

        assertEquals(1.0, bracketRemainingFraction(225, 300, 225), 0.0001)
        assertEquals((300 - 299) / 75.0, bracketRemainingFraction(225, 300, 299), 0.0001)
        assertEquals(0.0, bracketRemainingFraction(225, 300, 300), 0.0001)

        assertEquals(BracketProgress.FULL, bracketProgress(bracketRemainingFraction("1-75", 1)))
        assertEquals(BracketProgress.PARTIAL, bracketProgress(bracketRemainingFraction("1-75", 38)))
        assertEquals(BracketProgress.COMPLETED, bracketProgress(bracketRemainingFraction("1-75", 75)))
        assertEquals(BracketProgress.PARTIAL, bracketProgress(bracketRemainingFraction("75-150", 110)))
        assertEquals("53% left · lvl 110 → 150", partialPhaseBadge(110, 150, bracketRemainingFraction("75-150", 110)))
    }

    @Test
    fun quantityScalingCeilsAndKeepsAtLeastOneWhilePartial() {
        assertEquals(0, scaledQuantity(10, 0.0))
        assertEquals(10, scaledQuantity(10, 1.0))
        assertEquals(6, scaledQuantity(10, 0.53))
        assertEquals(1, scaledQuantity(1, 0.01))
        assertEquals(20, scaledQuantity(36, 40.0 / 75.0))
        assertEquals(0, scaledQuantity(0, 0.5))
    }

    @Test
    fun completedPartialAndFullBracketsScaleCostAndRecovery() {
        val profession = sampleProfession()
        val quotes = mapOf(
            1L to quote(1, 100),
            2L to quote(2, 50),
            10L to quote(10, 200),
            20L to quote(20, 80),
        )
        val full = planProfession(profession, emptySet(), quotes, MedianWindow.DAYS_7, skillLevel = 1)
        assertEquals(1.0, full.brackets[0].remainingFraction, 0.0001)
        assertEquals(BracketProgress.FULL, full.brackets[0].progress)
        // 2*100 + 4*50 = 400, vendor output 2*40 = 80, AH max(40, round(200*0.95)=190)*2 = 380
        assertEquals(400L, full.brackets[0].remainingCopper)
        assertEquals(80L, full.brackets[0].cashBack.vendorRecoveryCopper)
        assertEquals(380L, full.brackets[0].cashBack.ahRecoveryCopper)

        val mid = planProfession(profession, emptySet(), quotes, MedianWindow.DAYS_7, skillLevel = 110)
        val apprentice = mid.brackets.first { it.bracket.id == "1-75" }
        val journeyman = mid.brackets.first { it.bracket.id == "75-150" }
        val expert = mid.brackets.first { it.bracket.id == "150-225" }
        assertEquals(BracketProgress.COMPLETED, apprentice.progress)
        assertEquals(0L, apprentice.remainingCopper)
        assertEquals(0L, apprentice.cashBack.ahRecoveryCopper)
        assertEquals(BracketProgress.PARTIAL, journeyman.progress)
        val fraction = (150 - 110) / 75.0
        assertEquals(fraction, journeyman.remainingFraction, 0.0001)
        val scaledMats = scaledQuantity(10, fraction)
        assertEquals(scaledMats, journeyman.mats.single().remainingQuantity)
        assertEquals(scaledMats * 50L, journeyman.remainingCopper)
        val scaledOutputs = scaledQuantity(4, fraction)
        assertEquals(scaledOutputs * 25L, journeyman.cashBack.vendorRecoveryCopper)
        // max(25, round(80*0.95)=76) * scaledOutputs
        assertEquals(76L * scaledOutputs, journeyman.cashBack.ahRecoveryCopper)
        assertEquals(BracketProgress.FULL, expert.progress)
        assertEquals(1.0, expert.remainingFraction, 0.0001)

        assertEquals(
            journeyman.remainingCopper + expert.remainingCopper + mid.brackets.first { it.bracket.id == "225-300" }.remainingCopper,
            mid.remainingCopper,
        )
        assertTrue(mid.remainingCopper < full.remainingCopper)
        assertEquals(0L, cashBackForScope(mid, PhaseScope.PHASE_1_75).materialCostCopper)
        assertEquals(journeyman.cashBack.ahRecoveryCopper, cashBackForScope(mid, PhaseScope.PHASE_75_150).ahRecoveryCopper)
        assertEquals(mid.cashBack.materialCostCopper, cashBackForScope(mid, PhaseScope.FULL_REMAINING).materialCostCopper)
    }

    @Test
    fun zeroCostAndZeroOutputBracketsStaySafe() {
        val profession = Profession(
            id = "empty",
            name = "Empty",
            notes = "",
            brackets = listOf(
                ProfessionBracket(
                    id = "75-150",
                    tier = "Journeyman",
                    range = "75–150",
                    mats = listOf(ProfessionMat(9, "Free", 3, MatSource.VENDOR, 0, null)),
                    outputs = emptyList(),
                ),
            ),
        )
        val plan = planProfession(profession, emptySet(), emptyMap(), MedianWindow.DAYS_7, skillLevel = 110)
        val bracket = plan.brackets.single()
        assertEquals(BracketProgress.PARTIAL, bracket.progress)
        assertEquals(0L, bracket.remainingCopper)
        assertEquals(0L, bracket.cashBack.vendorRecoveryCopper)
        assertEquals(0L, bracket.cashBack.ahRecoveryCopper)
        assertNull(bracket.cashBack.vendorRecoveryPct)
        assertNull(bracket.cashBack.ahRecoveryPct)
        assertFalse(bracket.cashBack.ahRecoveryPct?.isNaN() == true)
    }

    @Test
    fun phaseScopePillsFollowTheCurrentSkillLevel() {
        assertEquals("1–300", remainingRangeLabel(1))
        assertEquals("110–300", remainingRangeLabel(110))
        assertEquals("1–75", phasePillLabel(skillPhase("1-75")!!, 1))
        assertEquals("1–75", phasePillLabel(skillPhase("1-75")!!, 110))
        assertEquals("110–150", phasePillLabel(skillPhase("75-150")!!, 110))
        assertEquals("150–225", phasePillLabel(skillPhase("150-225")!!, 110))
        assertEquals(PhaseScope.PHASE_75_150, phaseScopeFor("75-150"))
        assertEquals(PhaseScope.FULL_REMAINING, phaseScopeFor("unknown"))
        assertEquals(0, clampSkillLevel(-4))
        assertEquals(299, clampSkillLevel(400))
        assertEquals(DEFAULT_SKILL_LEVEL, 1)
    }

    @Test
    fun skillLevelsPersistIndependentlyPerProfession() {
        val store = ProfessionSkillLevels()
        assertEquals(1, store.level("alchemy"))
        store.save("alchemy", 110)
        store.save("tailoring", 225)
        store.save("cooking", 400)
        assertEquals(110, store.level("alchemy"))
        assertEquals(225, store.level("tailoring"))
        assertEquals(299, store.level("cooking"))
        assertEquals(1, store.level("engineering"))
        val restored = ProfessionSkillLevels(store.snapshot())
        assertEquals(110, restored.level("alchemy"))
        assertEquals(225, restored.level("tailoring"))
        assertEquals("profession_skill_alchemy", skillLevelPrefKey("alchemy"))
        restored.save("alchemy", 1)
        assertEquals(1, restored.level("alchemy"))
        assertEquals(225, restored.level("tailoring"))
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
                        ProfessionMat(1, "Dust", 2, MatSource.AH, null, null),
                        ProfessionMat(2, "Cloth", 4, MatSource.AH, null, null),
                    ),
                    outputs = listOf(ProfessionOutput(10, "Wand", 2, 40)),
                ),
                ProfessionBracket(
                    id = "75-150",
                    tier = "Journeyman",
                    range = "75–150",
                    mats = listOf(ProfessionMat(2, "Cloth", 10, MatSource.AH, null, null)),
                    outputs = listOf(ProfessionOutput(20, "Elixir", 4, 25)),
                ),
                ProfessionBracket(
                    id = "150-225",
                    tier = "Expert",
                    range = "150–225",
                    mats = listOf(ProfessionMat(1, "Dust", 6, MatSource.AH, null, null)),
                    outputs = emptyList(),
                ),
                ProfessionBracket(
                    id = "225-300",
                    tier = "Artisan",
                    range = "225–300",
                    mats = listOf(ProfessionMat(2, "Cloth", 8, MatSource.AH, null, null)),
                    outputs = emptyList(),
                ),
            ),
        )
    }

    private fun quote(id: Long, min: Long) = ProfessionQuote(
        itemId = id,
        minUnit = min,
        median24 = min,
        median7d = min,
        median30d = min,
        snapshot = "2026-12-20T10:00:00Z",
    )
}
