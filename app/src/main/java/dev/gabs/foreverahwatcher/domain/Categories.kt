package dev.gabs.foreverahwatcher.domain

const val FAVOURITES_CATEGORY_NAME = "Favourites"
const val FAVOURITES_CATEGORY_ID = 1L

data class WatchCategory(
    val id: Long,
    val name: String,
    val builtIn: Boolean,
    val sortOrder: Int,
)

fun cleanCategoryName(raw: String): String? {
    val name = raw.trim().replace(Regex("\\s+"), " ")
    if (name.isEmpty() || name.length > 32) return null
    return name
}

fun categoryNameTaken(name: String, categories: List<WatchCategory>, ignoreId: Long? = null): Boolean {
    return categories.any { it.id != ignoreId && it.name.equals(name, ignoreCase = true) }
}

fun canDeleteCategory(category: WatchCategory): Boolean = !category.builtIn

fun canRenameCategory(category: WatchCategory): Boolean = !category.builtIn

/**
 * In-memory category book used by unit tests. Room stores the same rules:
 * Favourites stays, custom categories can be created, renamed, and deleted,
 * and deleting a category moves its items back to Favourites.
 */
class CategoryBook(
    categories: List<WatchCategory> = listOf(
        WatchCategory(FAVOURITES_CATEGORY_ID, FAVOURITES_CATEGORY_NAME, builtIn = true, sortOrder = 0),
    ),
    assignments: Map<Long, Long> = emptyMap(),
) {
    private val categories = categories.toMutableList()
    private val assignments = assignments.toMutableMap()
    private var nextId = (categories.maxOfOrNull { it.id } ?: 0L) + 1L

    fun all(): List<WatchCategory> = categories.sortedWith(compareBy({ it.sortOrder }, { it.name.lowercase() }))

    fun categoryOf(watchId: Long): Long = assignments[watchId] ?: FAVOURITES_CATEGORY_ID

    fun create(rawName: String): WatchCategory? {
        val name = cleanCategoryName(rawName) ?: return null
        if (categoryNameTaken(name, categories)) return null
        val created = WatchCategory(nextId++, name, builtIn = false, sortOrder = categories.size)
        categories += created
        return created
    }

    fun rename(id: Long, rawName: String): Boolean {
        val category = categories.firstOrNull { it.id == id } ?: return false
        if (!canRenameCategory(category)) return false
        val name = cleanCategoryName(rawName) ?: return false
        if (categoryNameTaken(name, categories, ignoreId = id)) return false
        val index = categories.indexOf(category)
        categories[index] = category.copy(name = name)
        return true
    }

    fun delete(id: Long): Boolean {
        val category = categories.firstOrNull { it.id == id } ?: return false
        if (!canDeleteCategory(category)) return false
        categories.remove(category)
        assignments.replaceAll { _, categoryId -> if (categoryId == id) FAVOURITES_CATEGORY_ID else categoryId }
        return true
    }

    fun assign(watchId: Long, categoryId: Long): Boolean {
        if (categories.none { it.id == categoryId }) return false
        assignments[watchId] = categoryId
        return true
    }
}
