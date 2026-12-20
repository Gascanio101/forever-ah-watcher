package dev.gabs.foreverahwatcher.domain

import kotlin.math.ceil
import kotlin.math.roundToInt

const val MIN_SKILL_LEVEL = 0
const val MAX_SKILL_LEVEL = 299
const val DEFAULT_SKILL_LEVEL = 1
const val PROFESSION_MAX_SKILL = 300

data class SkillPhase(
    val id: String,
    val min: Int,
    val max: Int,
    val rangeLabel: String,
)

val SKILL_PHASES = listOf(
    SkillPhase("1-75", 1, 75, "1–75"),
    SkillPhase("75-150", 75, 150, "75–150"),
    SkillPhase("150-225", 150, 225, "150–225"),
    SkillPhase("225-300", 225, 300, "225–300"),
)

enum class BracketProgress { COMPLETED, PARTIAL, FULL }

enum class PhaseScope {
    FULL_REMAINING,
    PHASE_1_75,
    PHASE_75_150,
    PHASE_150_225,
    PHASE_225_300,
}

fun clampSkillLevel(level: Int): Int = level.coerceIn(MIN_SKILL_LEVEL, MAX_SKILL_LEVEL)

fun skillPhase(bracketId: String): SkillPhase? = SKILL_PHASES.firstOrNull { it.id == bracketId }

fun skillPhase(scope: PhaseScope): SkillPhase? {
    return when (scope) {
        PhaseScope.FULL_REMAINING -> null
        PhaseScope.PHASE_1_75 -> SKILL_PHASES[0]
        PhaseScope.PHASE_75_150 -> SKILL_PHASES[1]
        PhaseScope.PHASE_150_225 -> SKILL_PHASES[2]
        PhaseScope.PHASE_225_300 -> SKILL_PHASES[3]
    }
}

fun phaseScopeFor(bracketId: String): PhaseScope {
    return when (bracketId) {
        "1-75" -> PhaseScope.PHASE_1_75
        "75-150" -> PhaseScope.PHASE_75_150
        "150-225" -> PhaseScope.PHASE_150_225
        "225-300" -> PhaseScope.PHASE_225_300
        else -> PhaseScope.FULL_REMAINING
    }
}

/**
 * Remaining fraction of a skill bracket at [level].
 *
 * `1–75` is `1.0` at or below skill 1, `0.0` at or above 75, otherwise
 * `(75 - level) / 75.0`. Later brackets use
 * `((max - level) / (max - min)).coerceIn(0.0, 1.0)`.
 */
fun bracketRemainingFraction(min: Int, max: Int, level: Int): Double {
    if (min <= 1 && max == 75) {
        return when {
            level <= 1 -> 1.0
            level >= 75 -> 0.0
            else -> ((75 - level).toDouble() / 75.0).coerceIn(0.0, 1.0)
        }
    }
    val span = (max - min).toDouble()
    if (span <= 0.0) return 0.0
    return ((max - level).toDouble() / span).coerceIn(0.0, 1.0)
}

fun bracketRemainingFraction(phase: SkillPhase, level: Int): Double {
    return bracketRemainingFraction(phase.min, phase.max, level)
}

fun bracketRemainingFraction(bracketId: String, level: Int): Double {
    val phase = skillPhase(bracketId) ?: return 1.0
    return bracketRemainingFraction(phase, level)
}

fun bracketProgress(fraction: Double): BracketProgress {
    return when {
        fraction <= 0.0 -> BracketProgress.COMPLETED
        fraction >= 1.0 -> BracketProgress.FULL
        else -> BracketProgress.PARTIAL
    }
}

fun scaledQuantity(quantity: Int, fraction: Double): Int {
    if (quantity <= 0 || fraction <= 0.0) return 0
    if (fraction >= 1.0) return quantity
    return ceil(quantity.toDouble() * fraction).toInt().coerceAtLeast(1)
}

fun scaleOutputs(outputs: List<ProfessionOutput>, fraction: Double): List<ProfessionOutput> {
    if (fraction <= 0.0) return emptyList()
    if (fraction >= 1.0) return outputs
    return outputs.map { output -> output.copy(quantity = scaledQuantity(output.quantity, fraction)) }
}

fun remainingRangeLabel(level: Int): String {
    val skill = clampSkillLevel(level)
    return if (skill > 1) "$skill–300" else "1–300"
}

fun phasePillLabel(phase: SkillPhase, level: Int): String {
    val progress = bracketProgress(bracketRemainingFraction(phase, level))
    return if (progress == BracketProgress.PARTIAL) {
        "${clampSkillLevel(level)}–${phase.max}"
    } else {
        phase.rangeLabel
    }
}

fun scopeSummaryLabel(scope: PhaseScope, level: Int): String {
    val phase = skillPhase(scope)
    return if (phase == null) remainingRangeLabel(level) else phasePillLabel(phase, level)
}

fun partialPhaseBadge(level: Int, max: Int, fraction: Double): String {
    val pct = (fraction * 100.0).roundToInt().coerceIn(1, 99)
    return "$pct% left · lvl ${clampSkillLevel(level)} → $max"
}

fun remainingPercentLabel(fraction: Double): String {
    val pct = (fraction * 100.0).roundToInt().coerceIn(1, 99)
    return "$pct% left"
}

fun activeBracketId(level: Int): String {
    return SKILL_PHASES.firstOrNull { bracketRemainingFraction(it, level) > 0.0 }?.id ?: "225-300"
}

fun skillLevelPrefKey(professionId: String): String = "profession_skill_$professionId"

/**
 * In-memory per-profession skill levels used by unit tests and as the
 * persistence contract for [dev.gabs.foreverahwatcher.data.prefs.SettingsStore].
 */
class ProfessionSkillLevels(
    initial: Map<String, Int> = emptyMap(),
) {
    private val levels = initial.mapValues { clampSkillLevel(it.value) }.toMutableMap()

    fun level(professionId: String): Int {
        return levels[professionId] ?: DEFAULT_SKILL_LEVEL
    }

    fun save(professionId: String, level: Int) {
        levels[professionId] = clampSkillLevel(level)
    }

    fun snapshot(): Map<String, Int> = levels.toMap()
}

fun cashBackForScope(plan: ProfessionPlan, scope: PhaseScope): CashBack {
    val phase = skillPhase(scope) ?: return plan.cashBack
    return plan.brackets.firstOrNull { it.bracket.id == phase.id }?.cashBack ?: plan.cashBack
}

fun remainingCopperForScope(plan: ProfessionPlan, scope: PhaseScope): Long {
    return cashBackForScope(plan, scope).materialCostCopper
}

fun savingsForScope(plan: ProfessionPlan, scope: PhaseScope): Long {
    val phase = skillPhase(scope) ?: return plan.savingsCopper
    val bracket = plan.brackets.firstOrNull { it.bracket.id == phase.id } ?: return plan.savingsCopper
    return bracket.medianRemainingCopper - bracket.remainingCopper
}
