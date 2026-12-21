package dev.gabs.foreverahwatcher.domain

enum class HouseFaction { ALLIANCE, HORDE, NEUTRAL }

enum class UnlockKind { TRAINER, VENDOR_BOOK, QUEST }

data class TrainerSpot(
    val npcName: String,
    val zone: String,
    val subzone: String,
    val x: Double,
    val y: Double,
    val mapUrl: String,
    val note: String? = null,
    val kind: UnlockKind = UnlockKind.TRAINER,
    val roleLabel: String? = null,
)

fun TrainerSpot.displayRole(): String = roleLabel ?: unlockKindLabel(kind)

data class TrainerUnlock(
    val professionId: String,
    val bracketId: String,
    val thresholdLabel: String,
    val alliance: TrainerSpot? = null,
    val horde: TrainerSpot? = null,
    val both: TrainerSpot? = null,
)

private val ALLIANCE_HOUSE_IDS = setOf(110, 111, 112, 119, 123)
private val HORDE_HOUSE_IDS = setOf(113, 114, 115, 120, 124)

fun houseFaction(house: House?): HouseFaction {
    if (house == null) return HouseFaction.NEUTRAL
    if (house.houseType.equals("unified", ignoreCase = true) || house.houseId == 0) {
        return HouseFaction.NEUTRAL
    }
    if (house.houseId in ALLIANCE_HOUSE_IDS) return HouseFaction.ALLIANCE
    if (house.houseId in HORDE_HOUSE_IDS) return HouseFaction.HORDE
    val name = house.name
    return when {
        name.contains("Alliance", ignoreCase = true) || name.contains("聯盟") || name.contains("얼라이언스") ->
            HouseFaction.ALLIANCE
        name.contains("Horde", ignoreCase = true) || name.contains("部落") || name.contains("호드") ->
            HouseFaction.HORDE
        else -> HouseFaction.NEUTRAL
    }
}

fun trainerUnlock(
    trainers: List<TrainerUnlock>,
    professionId: String,
    bracketId: String,
): TrainerUnlock? {
    return trainers.firstOrNull { it.professionId == professionId && it.bracketId == bracketId }
}

fun gatheringUnlocks(trainers: List<TrainerUnlock>, professionId: String): List<TrainerUnlock> {
    val order = listOf("75-150", "150-225", "225-300")
    return order.mapNotNull { bracketId -> trainerUnlock(trainers, professionId, bracketId) }
}

fun inferUnlockKind(subzone: String?, note: String?): UnlockKind {
    val haystack = listOfNotNull(subzone, note).joinToString(" ")
    return when {
        haystack.contains("Quest", ignoreCase = true) -> UnlockKind.QUEST
        haystack.contains("Vendor", ignoreCase = true) ||
            haystack.contains("book", ignoreCase = true) -> UnlockKind.VENDOR_BOOK
        else -> UnlockKind.TRAINER
    }
}

fun unlockKindLabel(kind: UnlockKind): String {
    return when (kind) {
        UnlockKind.TRAINER -> "TRAINER"
        UnlockKind.VENDOR_BOOK -> "VENDOR BOOK"
        UnlockKind.QUEST -> "QUEST UNLOCK"
    }
}

fun rankLabel(bracketId: String): String {
    return when (bracketId) {
        "75-150" -> "JOURNEYMAN · 75"
        "150-225" -> "EXPERT · 150"
        "225-300" -> "ARTISAN · 225"
        else -> bracketId
    }
}

fun gatheringFaction(
    houseFaction: HouseFaction,
    override: HouseFaction?,
): HouseFaction {
    if (override == HouseFaction.ALLIANCE || override == HouseFaction.HORDE) return override
    return if (houseFaction == HouseFaction.HORDE) HouseFaction.HORDE else HouseFaction.ALLIANCE
}

/**
 * Alliance and Horde houses lock to that faction. Neutral and Blackwater houses
 * use [neutralChoice]. A shared trainer such as Annora ignores faction.
 */
fun selectTrainerSpot(
    unlock: TrainerUnlock,
    houseFaction: HouseFaction,
    neutralChoice: HouseFaction = HouseFaction.ALLIANCE,
): TrainerSpot? {
    unlock.both?.let { return it }
    val faction = when (houseFaction) {
        HouseFaction.NEUTRAL -> if (neutralChoice == HouseFaction.HORDE) HouseFaction.HORDE else HouseFaction.ALLIANCE
        else -> houseFaction
    }
    return if (faction == HouseFaction.HORDE) unlock.horde else unlock.alliance
}

fun showsFactionToggle(unlock: TrainerUnlock, houseFaction: HouseFaction): Boolean {
    return unlock.both == null && houseFaction == HouseFaction.NEUTRAL
}

fun unlockCaption(thresholdLabel: String): String {
    return thresholdLabel.replace(" (", " · ").removeSuffix(")")
}

fun trainerPlace(spot: TrainerSpot): String {
    return if (spot.subzone.isBlank()) spot.zone else "${spot.zone} · ${spot.subzone}"
}

fun trainerCoords(spot: TrainerSpot): String {
    return "${formatCoord(spot.x)}, ${formatCoord(spot.y)}"
}

/** Map a 0–100 zone coordinate onto a 0–1 fraction of the map image. */
fun pinFraction(percent: Double): Float {
    return (percent / 100.0).toFloat().coerceIn(0f, 1f)
}

private fun formatCoord(value: Double): String {
    return if (value % 1.0 == 0.0) String.format(java.util.Locale.US, "%.1f", value) else value.toString()
}
