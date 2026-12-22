package dev.gabs.foreverahwatcher.data

import android.content.Context
import dev.gabs.foreverahwatcher.domain.CraftMat
import dev.gabs.foreverahwatcher.domain.CraftRecipe
import dev.gabs.foreverahwatcher.domain.MatSource
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

fun loadCraftRecipes(context: Context): List<CraftRecipe> {
    val raw = context.assets.open("craft-recipes.json").bufferedReader().use { it.readText() }
    return parseCraftRecipes(raw)
}

fun parseCraftRecipes(raw: String): List<CraftRecipe> {
    val element = Json.parseToJsonElement(raw)
    val rows = when (element) {
        is JsonArray -> element
        is JsonObject -> element["recipes"] as? JsonArray ?: return emptyList()
        else -> return emptyList()
    }
    return rows.mapNotNull { row -> (row as? JsonObject)?.let(::parseCraftRecipe) }
        .distinctBy { it.itemId }
}

private fun parseCraftRecipe(obj: JsonObject): CraftRecipe? {
    val itemId = obj.number("itemId") ?: return null
    val mats = (obj["mats"] as? JsonArray)?.mapNotNull { row ->
        (row as? JsonObject)?.let(::parseCraftMat)
    }.orEmpty()
    if (mats.isEmpty()) return null
    return CraftRecipe(
        itemId = itemId,
        name = obj.text("name") ?: "Item #$itemId",
        professionId = obj.text("professionId").orEmpty(),
        professionName = obj.text("professionName") ?: obj.text("professionId").orEmpty(),
        yield = (obj.number("yield") ?: 1L).toInt().coerceAtLeast(1),
        matsSummary = obj.text("matsSummary").orEmpty(),
        vendorSellCopper = obj.number("vendorSellCopper") ?: 0L,
        mats = mats,
    )
}

private fun parseCraftMat(obj: JsonObject): CraftMat? {
    val itemId = obj.number("itemId") ?: return null
    val source = if (obj.text("source").equals("vendor", ignoreCase = true)) MatSource.VENDOR else MatSource.AH
    return CraftMat(
        itemId = itemId,
        name = obj.text("name") ?: "Item #$itemId",
        quantity = (obj.number("quantity") ?: 0L).toInt(),
        source = source,
        vendorCopper = obj.number("vendorCopper"),
    )
}

private fun JsonObject.text(name: String): String? {
    val primitive = this[name] as? JsonPrimitive ?: return null
    return primitive.contentOrNull?.takeIf { it.isNotBlank() && it != "null" }
}

private fun JsonObject.number(name: String): Long? {
    val primitive = this[name] as? JsonPrimitive ?: return null
    return primitive.longOrNull ?: primitive.contentOrNull?.toDoubleOrNull()?.toLong()
}
