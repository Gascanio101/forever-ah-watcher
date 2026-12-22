package dev.gabs.foreverahwatcher.domain

const val LOCAL_SEARCH_LIMIT = 25

fun normalizeSearchQuery(query: String): String = query.trim().take(64)

fun searchQueryReady(query: String): Boolean {
    val trimmed = normalizeSearchQuery(query)
    if (trimmed.isEmpty()) return false
    val numeric = trimmed.all { it.isDigit() }
    return numeric || trimmed.length >= 2
}

private data class RankedItemSummary(
    val rank: Int,
    val nameLower: String,
    val item: ItemSummary,
)

private val RANKED_ITEM_ORDER: Comparator<RankedItemSummary> =
    compareBy<RankedItemSummary> { it.rank }
        .thenBy { it.nameLower }
        .thenBy { it.item.itemId }

/**
 * Rank local catalog hits the same way a name search is scanned:
 * exact id, exact name, prefix, then substring. Case is ignored.
 */
fun searchCatalog(
    items: List<ItemSummary>,
    query: String,
    limit: Int = LOCAL_SEARCH_LIMIT,
): List<ItemSummary> {
    val trimmed = normalizeSearchQuery(query)
    if (!searchQueryReady(trimmed) || limit <= 0) return emptyList()
    val numeric = trimmed.all { it.isDigit() }
    val needle = trimmed.lowercase()
    val best = LinkedHashMap<Long, RankedItemSummary>()
    items.forEach { item ->
        val nameLower = item.name.lowercase()
        val rank = catalogRank(item, nameLower, needle, numeric, trimmed) ?: return@forEach
        val previous = best[item.itemId]
        if (previous == null || RANKED_ITEM_ORDER.compare(previous, RankedItemSummary(rank, nameLower, item)) > 0) {
            best[item.itemId] = RankedItemSummary(rank, nameLower, item)
        }
    }
    if (best.isEmpty()) return emptyList()
    return topN(best.values.toList(), limit, RANKED_ITEM_ORDER).map { it.item }
}

fun mergeCatalog(existing: List<ItemSummary>, incoming: List<ItemSummary>): List<ItemSummary> {
    if (incoming.isEmpty()) return existing
    val byId = LinkedHashMap<Long, ItemSummary>()
    existing.forEach { byId[it.itemId] = it }
    incoming.forEach { item ->
        val previous = byId[item.itemId]
        byId[item.itemId] = if (previous == null) item else previous.merge(item)
    }
    return byId.values.toList()
}

fun professionCatalogItems(professions: List<Profession>): List<ItemSummary> {
    val items = ArrayList<ItemSummary>()
    professions.forEach { profession ->
        profession.brackets.forEach { bracket ->
            bracket.mats.forEach { mat ->
                items += ItemSummary(mat.itemId, mat.name, null, null, null, true)
            }
            bracket.outputs.forEach { output ->
                items += ItemSummary(output.itemId, output.name, null, null, null, true)
            }
            bracket.crafts.forEach { craft ->
                val id = craft.itemId ?: return@forEach
                items += ItemSummary(id, craft.name, null, null, null, true)
            }
        }
    }
    return mergeCatalog(emptyList(), items)
}

private fun catalogRank(
    item: ItemSummary,
    nameLower: String,
    needle: String,
    numeric: Boolean,
    raw: String,
): Int? {
    if (numeric && item.itemId.toString() == raw) return 0
    return when {
        nameLower == needle -> 1
        nameLower.startsWith(needle) -> 2
        nameLower.contains(needle) -> 3
        numeric && item.itemId.toString().contains(raw) -> 4
        else -> null
    }
}

private fun ItemSummary.merge(other: ItemSummary): ItemSummary {
    return ItemSummary(
        itemId = itemId,
        name = if (other.name.isNotBlank() && !other.name.startsWith("Item #")) other.name else name,
        quality = other.quality ?: quality,
        itemClass = other.itemClass ?: itemClass,
        itemSubclass = other.itemSubclass ?: itemSubclass,
        hasIcon = other.hasIcon || hasIcon,
    )
}

fun escapeLike(raw: String): String {
    return raw.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
}
