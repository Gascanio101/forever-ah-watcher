package dev.gabs.foreverahwatcher.domain

enum class ProfessionSection { CRAFTING, GATHERING }

enum class ProfessionGroup { PRIMARY_CRAFTING, SECONDARY, GATHERING }

data class ProfessionChoice(
    val id: String,
    val name: String,
    val group: ProfessionGroup,
    val subtitle: String,
    val isNew: Boolean,
)

val PRIMARY_CRAFTING_IDS = listOf(
    "alchemy",
    "blacksmithing",
    "enchanting",
    "engineering",
    "leatherworking",
    "tailoring",
)

val SECONDARY_PROFESSION_IDS = listOf("cooking", "first_aid")

val CRAFTING_PROFESSION_IDS = PRIMARY_CRAFTING_IDS + SECONDARY_PROFESSION_IDS

val GATHERING_PROFESSION_IDS = listOf("herbalism", "mining", "skinning", "fishing")

val ALL_PROFESSION_IDS = CRAFTING_PROFESSION_IDS + GATHERING_PROFESSION_IDS

const val DEFAULT_CRAFTING_PROFESSION_ID = "alchemy"
const val DEFAULT_GATHERING_PROFESSION_ID = "herbalism"

fun professionGroup(id: String): ProfessionGroup {
    return when (id) {
        in PRIMARY_CRAFTING_IDS -> ProfessionGroup.PRIMARY_CRAFTING
        in SECONDARY_PROFESSION_IDS -> ProfessionGroup.SECONDARY
        in GATHERING_PROFESSION_IDS -> ProfessionGroup.GATHERING
        else -> ProfessionGroup.PRIMARY_CRAFTING
    }
}

fun professionSubtitle(id: String): String {
    return when (id) {
        "alchemy" -> "Herbs, vials & elixirs · Forever route"
        "blacksmithing" -> "Stone, bars & plate · Forever ~25 yellow"
        "enchanting" -> "Dusts, essences & rods · Forever route"
        "engineering" -> "Bombs, bars & schematics · 1–300"
        "leatherworking" -> "Hides & leather · Forever ~25 yellow"
        "tailoring" -> "Cloth & bolts · Forever ~25 yellow"
        "cooking" -> "Fish & meat · Book (150) & Quest (225)"
        "first_aid" -> "Cloth / Healing Pots · Book & Triage quest"
        "herbalism" -> "Herbs · capital trainers teach 1–300"
        "mining" -> "Ore & stone · capital trainers teach 1–300"
        "skinning" -> "Leather & hides · capital trainers teach 1–300"
        "fishing" -> "Fish · Book (150) & quest (225)"
        else -> "1–300 Forever route"
    }
}

fun professionDisplayName(id: String): String {
    return when (id) {
        "first_aid" -> "First Aid"
        else -> id.replaceFirstChar { it.uppercase() }
    }
}

fun isNewProfession(id: String): Boolean {
    return id in setOf("alchemy", "engineering", "cooking", "first_aid")
}

fun craftingChoices(professions: List<Profession>): List<ProfessionChoice> {
    val byId = professions.associateBy { it.id }
    return CRAFTING_PROFESSION_IDS.mapNotNull { id ->
        val profession = byId[id] ?: return@mapNotNull null
        ProfessionChoice(
            id = id,
            name = profession.name,
            group = professionGroup(id),
            subtitle = professionSubtitle(id),
            isNew = isNewProfession(id),
        )
    }
}

fun groupedCraftingChoices(professions: List<Profession>): Pair<List<ProfessionChoice>, List<ProfessionChoice>> {
    val choices = craftingChoices(professions)
    return choices.filter { it.group == ProfessionGroup.PRIMARY_CRAFTING } to
        choices.filter { it.group == ProfessionGroup.SECONDARY }
}

fun gatheringChoices(): List<ProfessionChoice> {
    return GATHERING_PROFESSION_IDS.map { id ->
        ProfessionChoice(
            id = id,
            name = professionDisplayName(id),
            group = ProfessionGroup.GATHERING,
            subtitle = professionSubtitle(id),
            isNew = false,
        )
    }
}

fun defaultCraftingProfessionId(professions: List<Profession>): String {
    return professions.firstOrNull { it.id == DEFAULT_CRAFTING_PROFESSION_ID }?.id
        ?: professions.firstOrNull()?.id
        ?: DEFAULT_CRAFTING_PROFESSION_ID
}
