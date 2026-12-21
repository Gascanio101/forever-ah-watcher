package dev.gabs.foreverahwatcher.domain

sealed class CraftTap {
    data class ItemDetail(val itemId: Long, val name: String) : CraftTap()
    data class CraftInfo(
        val name: String,
        val spellId: Long?,
        val wowheadUrl: String,
        val matsSummary: String,
        val spellOnly: Boolean,
    ) : CraftTap()
}

fun wowheadItemId(url: String): Long? {
    val match = Regex("""/item=(\d+)""").find(url) ?: return null
    return match.groupValues[1].toLongOrNull()?.takeIf { it > 0L }
}

fun craftTap(craft: ProfessionCraft): CraftTap {
    val itemId = craft.itemId?.takeIf { it > 0L } ?: wowheadItemId(craft.wowheadUrl)
    if (itemId != null) {
        return CraftTap.ItemDetail(itemId, craft.name)
    }
    return CraftTap.CraftInfo(
        name = craft.name,
        spellId = craft.spellId,
        wowheadUrl = craft.wowheadUrl,
        matsSummary = craft.matsSummary,
        spellOnly = craft.spellId != null || craft.wowheadUrl.contains("/spell="),
    )
}

fun craftOpensItemDetail(craft: ProfessionCraft): Boolean = craftTap(craft) is CraftTap.ItemDetail

fun craftHasInAppView(craft: ProfessionCraft): Boolean {
    return when (craftTap(craft)) {
        is CraftTap.ItemDetail, is CraftTap.CraftInfo -> true
    }
}

fun unlistedItemMessage(latestCopper: Long?, historyEmpty: Boolean): String? {
    if (latestCopper != null) return null
    return if (historyEmpty) {
        "Not listed in this house right now. Bind-on-pickup crafts and unused items often have no auction history."
    } else {
        "Not listed in this house right now."
    }
}
