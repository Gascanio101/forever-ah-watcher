package dev.gabs.foreverahwatcher.data

import android.content.Context
import dev.gabs.foreverahwatcher.domain.CraftSourceType
import dev.gabs.foreverahwatcher.domain.MatSource
import dev.gabs.foreverahwatcher.domain.Profession
import dev.gabs.foreverahwatcher.domain.ProfessionBracket
import dev.gabs.foreverahwatcher.domain.ProfessionCraft
import dev.gabs.foreverahwatcher.domain.ProfessionMat
import dev.gabs.foreverahwatcher.domain.ProfessionOutput
import dev.gabs.foreverahwatcher.domain.ProfessionRecipe
import dev.gabs.foreverahwatcher.domain.RecipeSource
import dev.gabs.foreverahwatcher.domain.parseCraftSourceType
import dev.gabs.foreverahwatcher.domain.parseRecipeSourceType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

fun loadProfessionCatalog(context: Context): List<Profession> {
    val raw = context.assets.open("professions-1-300.json").bufferedReader().use { it.readText() }
    return parseProfessionCatalog(raw)
}

fun parseProfessionCatalog(raw: String): List<Profession> {
    val element = Json.parseToJsonElement(raw)
    val rows = when (element) {
        is JsonArray -> element
        is JsonObject -> element["professions"] as? JsonArray ?: return emptyList()
        else -> return emptyList()
    }
    return rows.mapNotNull { row -> (row as? JsonObject)?.let(::parseProfession) }
}

private fun parseProfession(obj: JsonObject): Profession? {
    val id = obj.text("id") ?: return null
    val brackets = (obj["brackets"] as? JsonArray)?.mapNotNull { row ->
        (row as? JsonObject)?.let(::parseBracket)
    }.orEmpty()
    return Profession(
        id = id,
        name = obj.text("name") ?: id,
        notes = obj.text("foreverNotes") ?: obj.text("notes").orEmpty(),
        brackets = brackets,
    )
}

private fun parseBracket(obj: JsonObject): ProfessionBracket? {
    val id = obj.text("id") ?: return null
    val mats = ((obj["materials"] ?: obj["mats"]) as? JsonArray)?.mapNotNull { row ->
        (row as? JsonObject)?.let(::parseMat)
    }.orEmpty()
    val outputs = (obj["outputs"] as? JsonArray)?.mapNotNull { row ->
        (row as? JsonObject)?.let(::parseOutput)
    }.orEmpty()
    val crafts = (obj["crafts"] as? JsonArray)?.mapNotNull { row ->
        (row as? JsonObject)?.let(::parseCraft)
    }.orEmpty()
    val recipes = (obj["recipes"] as? JsonArray)?.mapNotNull { row ->
        (row as? JsonObject)?.let(::parseRecipe)
    }.orEmpty()
    return ProfessionBracket(
        id = id,
        tier = obj.text("tier").orEmpty(),
        range = obj.text("range") ?: id,
        mats = mats,
        outputs = outputs,
        recipesSummary = obj.text("recipesSummary").orEmpty(),
        crafts = crafts,
        recipes = recipes,
    )
}

private fun parseMat(obj: JsonObject): ProfessionMat? {
    val id = obj.number("itemId") ?: obj.number("id") ?: return null
    val sourceRaw = obj.text("source") ?: obj.text("s")
    val source = if (sourceRaw == "vendor") MatSource.VENDOR else MatSource.AH
    return ProfessionMat(
        itemId = id,
        name = obj.text("name") ?: obj.text("n") ?: "Item #$id",
        quantity = (obj.number("quantity") ?: obj.number("q"))?.toInt() ?: 0,
        source = source,
        vendorCopper = obj.number("vendorPriceCopper") ?: obj.number("v"),
        note = obj.text("note"),
    )
}

private fun parseOutput(obj: JsonObject): ProfessionOutput? {
    val id = obj.number("itemId") ?: obj.number("id") ?: return null
    return ProfessionOutput(
        itemId = id,
        name = obj.text("name") ?: obj.text("n") ?: "Item #$id",
        quantity = (obj.number("quantity") ?: obj.number("q"))?.toInt() ?: 0,
        vendorSellCopper = obj.number("vendorSellCopper") ?: 0L,
        note = obj.text("note"),
    )
}

private fun parseCraft(obj: JsonObject): ProfessionCraft? {
    val name = obj.text("name") ?: return null
    val wowheadUrl = obj.text("wowheadUrl") ?: return null
    return ProfessionCraft(
        skillRange = obj.text("skillRange").orEmpty(),
        name = name,
        quantity = (obj.number("quantity") ?: 0L).toInt(),
        itemId = obj.number("itemId"),
        spellId = obj.number("spellId"),
        wowheadUrl = wowheadUrl,
        matsSummary = obj.text("matsSummary").orEmpty(),
        sourceType = parseCraftSourceType(obj.text("sourceType")),
        recipeItemId = obj.number("recipeItemId"),
    )
}

private fun parseRecipe(obj: JsonObject): ProfessionRecipe? {
    val name = obj.text("name") ?: return null
    val sources = (obj["sources"] as? JsonArray)?.mapNotNull { row ->
        (row as? JsonObject)?.let(::parseRecipeSource)
    }.orEmpty()
    return ProfessionRecipe(
        recipeItemId = obj.number("recipeItemId"),
        name = name,
        teaches = obj.text("teaches").orEmpty(),
        skillRange = obj.text("skillRange").orEmpty(),
        wowheadUrl = obj.text("wowheadUrl").orEmpty(),
        sources = sources,
    )
}

private fun parseRecipeSource(obj: JsonObject): RecipeSource? {
    val type = parseRecipeSourceType(obj.text("type")) ?: return null
    val title = obj.text("title") ?: return null
    return RecipeSource(
        type = type,
        faction = obj.text("faction") ?: "both",
        title = title,
        npcId = obj.number("npcId"),
        zone = obj.text("zone"),
        zoneId = obj.number("zoneId"),
        subzone = obj.text("subzone"),
        x = obj.decimal("x"),
        y = obj.decimal("y"),
        mapUrl = obj.text("mapUrl"),
        note = obj.text("note"),
    )
}

private fun JsonObject.text(name: String): String? {
    return (this[name] as? JsonPrimitive)?.contentOrNull
}

private fun JsonObject.number(name: String): Long? {
    val primitive = this[name] as? JsonPrimitive ?: return null
    return primitive.longOrNull ?: primitive.contentOrNull?.toLongOrNull()
}

private fun JsonObject.decimal(name: String): Double? {
    val primitive = this[name] as? JsonPrimitive ?: return null
    return primitive.doubleOrNull ?: primitive.contentOrNull?.toDoubleOrNull()
}
