package dev.gabs.foreverahwatcher.domain

enum class CraftSourceType { TRAINER, RECIPE }

enum class RecipeSourceType { VENDOR, QUEST, DROP, REPUTATION, AH }

enum class BracketGuideSection { ALL, CRAFTS, RECIPES, MATERIALS, TRAINER }

data class ProfessionCraft(
    val skillRange: String,
    val name: String,
    val quantity: Int,
    val itemId: Long?,
    val spellId: Long?,
    val wowheadUrl: String,
    val matsSummary: String,
    val sourceType: CraftSourceType,
    val recipeItemId: Long? = null,
)

data class ProfessionRecipe(
    val recipeItemId: Long?,
    val name: String,
    val teaches: String,
    val skillRange: String,
    val wowheadUrl: String,
    val sources: List<RecipeSource>,
)

data class RecipeSource(
    val type: RecipeSourceType,
    val faction: String,
    val title: String,
    val npcId: Long? = null,
    val zone: String? = null,
    val zoneId: Long? = null,
    val subzone: String? = null,
    val x: Double? = null,
    val y: Double? = null,
    val mapUrl: String? = null,
    val note: String? = null,
)

data class FocusedBracketGuideState(
    val professionId: String,
    val bracketId: String,
    val section: BracketGuideSection = BracketGuideSection.ALL,
)

fun parseCraftSourceType(raw: String?): CraftSourceType {
    return if (raw.equals("recipe", ignoreCase = true)) CraftSourceType.RECIPE else CraftSourceType.TRAINER
}

fun parseRecipeSourceType(raw: String?): RecipeSourceType? {
    return when (raw?.lowercase()) {
        "vendor" -> RecipeSourceType.VENDOR
        "quest" -> RecipeSourceType.QUEST
        "drop" -> RecipeSourceType.DROP
        "reputation" -> RecipeSourceType.REPUTATION
        "ah" -> RecipeSourceType.AH
        else -> null
    }
}

fun craftSourceLabel(sourceType: CraftSourceType): String {
    return if (sourceType == CraftSourceType.RECIPE) "RECIPE REQ" else "TRAINER"
}

fun recipeSourceLabel(type: RecipeSourceType): String {
    return when (type) {
        RecipeSourceType.VENDOR -> "VENDOR"
        RecipeSourceType.QUEST -> "QUEST"
        RecipeSourceType.DROP -> "WORLD DROP"
        RecipeSourceType.REPUTATION -> "REPUTATION"
        RecipeSourceType.AH -> "AUCTION HOUSE"
    }
}

fun recipeFactionLabel(faction: String?): String? {
    return when (faction?.lowercase()) {
        "alliance" -> "ALLIANCE"
        "horde" -> "HORDE"
        "both" -> null
        else -> faction?.takeIf { it.isNotBlank() }?.uppercase()
    }
}

fun recipeSourcePlace(source: RecipeSource): String? {
    val zone = source.zone?.takeIf { it.isNotBlank() } ?: return null
    val subzone = source.subzone?.takeIf { it.isNotBlank() }
    val place = if (subzone == null) zone else "$zone · $subzone"
    val x = source.x
    val y = source.y
    return if (x != null && y != null) "$place (${formatGuideCoord(x)}, ${formatGuideCoord(y)})" else place
}

fun RecipeSource.canOpenMap(): Boolean {
    return !mapUrl.isNullOrBlank() && x != null && y != null
}

fun RecipeSource.toTrainerSpot(): TrainerSpot? {
    if (!canOpenMap()) return null
    return TrainerSpot(
        npcName = title,
        zone = zone.orEmpty(),
        subzone = subzone.orEmpty(),
        x = x!!,
        y = y!!,
        mapUrl = mapUrl!!,
        note = note,
        kind = when (type) {
            RecipeSourceType.QUEST -> UnlockKind.QUEST
            RecipeSourceType.VENDOR, RecipeSourceType.REPUTATION -> UnlockKind.VENDOR_BOOK
            else -> UnlockKind.TRAINER
        },
        roleLabel = recipeSourceLabel(type),
    )
}

fun scaledCraftQuantity(quantity: Int, remainingFraction: Double, progress: BracketProgress): Int {
    if (progress == BracketProgress.COMPLETED || remainingFraction >= 1.0) return quantity
    return scaledQuantity(quantity, remainingFraction)
}

fun craftInitials(name: String): String {
    val parts = name.split(' ', '-', '·').map { it.trim() }.filter { it.isNotEmpty() && it[0].isLetterOrDigit() }
    return when {
        parts.size >= 2 -> "${parts[0].first().uppercaseChar()}${parts[1].first().uppercaseChar()}"
        parts.isNotEmpty() -> parts[0].take(2).uppercase()
        else -> "?"
    }
}

fun bracketGuideChips(hasRecipes: Boolean): List<BracketGuideSection> {
    return buildList {
        add(BracketGuideSection.ALL)
        add(BracketGuideSection.CRAFTS)
        if (hasRecipes) add(BracketGuideSection.RECIPES)
        add(BracketGuideSection.MATERIALS)
        add(BracketGuideSection.TRAINER)
    }
}

fun bracketGuideChipLabel(section: BracketGuideSection): String {
    return when (section) {
        BracketGuideSection.ALL -> "All"
        BracketGuideSection.CRAFTS -> "Crafts"
        BracketGuideSection.RECIPES -> "Recipes"
        BracketGuideSection.MATERIALS -> "Materials"
        BracketGuideSection.TRAINER -> "Trainer"
    }
}

fun showsBracketSection(selected: BracketGuideSection, section: BracketGuideSection): Boolean {
    return selected == BracketGuideSection.ALL || selected == section
}

fun coerceBracketSection(section: BracketGuideSection, hasRecipes: Boolean): BracketGuideSection {
    return if (section == BracketGuideSection.RECIPES && !hasRecipes) BracketGuideSection.ALL else section
}

fun openFocusedBracket(professionId: String, bracketId: String): FocusedBracketGuideState {
    return FocusedBracketGuideState(professionId = professionId, bracketId = bracketId)
}

fun selectFocusedBracketSection(
    state: FocusedBracketGuideState,
    section: BracketGuideSection,
    hasRecipes: Boolean,
): FocusedBracketGuideState {
    return state.copy(section = coerceBracketSection(section, hasRecipes))
}

fun focusedBracketTitle(professionName: String, range: String): String = "$professionName · $range"

fun focusedBracketSubtitle(tier: String): String = "$tier · Focused Bracket Guide"

fun focusedBracketCostPill(costCopper: Long, ahRecoveryPct: Double?): String {
    return "${formatCopper(costCopper)} · AH ${formatRecoveryPercent(ahRecoveryPct)}"
}

private fun formatGuideCoord(value: Double): String {
    return if (value % 1.0 == 0.0) String.format(java.util.Locale.US, "%.1f", value) else value.toString()
}
