package dev.gabs.foreverahwatcher.domain

import java.util.Locale

/**
 * Website slug for a house. `eu-110` is region + house id, not the numeric
 * `house_key` the JSON API expects in `/v1/houses/{key}/...`.
 *
 * EU Alliance #110 is the PvP Alliance house. Its `house_key` on the live list
 * is 18. `/v1/houses` currently stamps `ruleset_id` 2 on every house, which the
 * Forever AH site calls "Normal", so the ruleset shown here comes from the
 * Blizzard house id instead.
 */
const val DEFAULT_HOUSE_SLUG = "eu-110"

private val RULESET_NAMES = mapOf(
    0 to "Demo",
    1 to "PvP",
    2 to "Normal",
    3 to "Roleplay",
    15 to "RP-PvP",
)

/**
 * Blizzard auction-house ids, the same numbers in every region.
 * 110/113/116 PvP, 111/114/117 PvE, 112/115/118 reserved,
 * 119/120/121 Roleplay, 123/124/125 Roleplay PvP.
 */
private val HOUSE_ID_RULESET = mapOf(
    110 to "PvP",
    113 to "PvP",
    116 to "PvP",
    111 to "PvE",
    114 to "PvE",
    117 to "PvE",
    112 to "Reserved",
    115 to "Reserved",
    118 to "Reserved",
    119 to "Roleplay",
    120 to "Roleplay",
    121 to "Roleplay",
    123 to "Roleplay PvP",
    124 to "Roleplay PvP",
    125 to "Roleplay PvP",
)

fun rulesetName(rulesetId: Int): String = RULESET_NAMES[rulesetId] ?: "Ruleset $rulesetId"

fun realmRuleset(house: House): String {
    if (house.houseType.equals("unified", ignoreCase = true) || house.houseId == 0) {
        return "All houses"
    }
    return HOUSE_ID_RULESET[house.houseId] ?: rulesetName(house.rulesetId)
}

fun houseSlug(house: House): String {
    return when (house.houseType.lowercase(Locale.US)) {
        "unified" -> "${house.region.lowercase(Locale.US)}-all"
        "demo" -> "demo"
        else -> "${house.region.lowercase(Locale.US)}-${house.houseId}"
    }
}

fun houseLabel(house: House): String {
    val region = house.region.uppercase(Locale.US)
    if (house.houseType.equals("unified", ignoreCase = true) || house.houseId == 0) {
        return "$region · ${house.name}"
    }
    return "$region · ${realmRuleset(house)} · ${house.name} (#${house.houseId})"
}

/**
 * Saved choice wins. Otherwise EU PvP Alliance, slug [DEFAULT_HOUSE_SLUG]
 * (region eu, house id 110).
 */
fun selectHouse(houses: List<House>, savedKey: Int?): House? {
    if (savedKey != null) {
        houses.firstOrNull { it.houseKey == savedKey }?.let { return it }
    }
    return houses.firstOrNull { houseSlug(it) == DEFAULT_HOUSE_SLUG } ?: houses.firstOrNull()
}

data class HouseGroup(val label: String, val houses: List<House>)

fun housesForPicker(houses: List<House>): List<HouseGroup> {
    return houses
        .groupBy { "${it.region.uppercase(Locale.US)} · ${realmRuleset(it)}" }
        .toSortedMap()
        .map { (label, group) ->
            HouseGroup(
                label = label,
                houses = group.sortedWith(
                    compareBy<House> { !it.houseType.equals("unified", ignoreCase = true) }
                        .thenBy { it.houseId }
                        .thenBy { it.name },
                ),
            )
        }
}
