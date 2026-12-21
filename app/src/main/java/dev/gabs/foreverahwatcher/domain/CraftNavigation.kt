package dev.gabs.foreverahwatcher.domain

sealed class CraftTap {
    data class ItemDetail(val itemId: Long, val name: String) : CraftTap()
    data class SpellInfo(
        val name: String,
        val spellId: Long?,
        val wowheadUrl: String,
        val matsSummary: String,
    ) : CraftTap()
    data class External(val wowheadUrl: String) : CraftTap()
}

fun craftTap(craft: ProfessionCraft): CraftTap {
    val itemId = craft.itemId
    if (itemId != null && itemId > 0L) {
        return CraftTap.ItemDetail(itemId, craft.name)
    }
    if (craft.spellId != null || craft.wowheadUrl.contains("/spell=")) {
        return CraftTap.SpellInfo(
            name = craft.name,
            spellId = craft.spellId,
            wowheadUrl = craft.wowheadUrl,
            matsSummary = craft.matsSummary,
        )
    }
    return CraftTap.External(craft.wowheadUrl)
}

fun craftOpensItemDetail(craft: ProfessionCraft): Boolean = craftTap(craft) is CraftTap.ItemDetail

fun unlistedItemMessage(latestCopper: Long?, historyEmpty: Boolean): String? {
    if (latestCopper != null) return null
    return if (historyEmpty) {
        "Not listed in this house right now. Bind-on-pickup crafts and unused items often have no auction history."
    } else {
        "Not listed in this house right now."
    }
}
