package dev.gabs.foreverahwatcher.data

import android.content.Context
import dev.gabs.foreverahwatcher.domain.MatSource
import dev.gabs.foreverahwatcher.domain.Profession
import dev.gabs.foreverahwatcher.domain.ProfessionBracket
import dev.gabs.foreverahwatcher.domain.ProfessionMat
import dev.gabs.foreverahwatcher.domain.ProfessionOutput
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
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
    return ProfessionBracket(
        id = id,
        tier = obj.text("tier").orEmpty(),
        range = obj.text("range") ?: id,
        mats = mats,
        outputs = outputs,
        recipesSummary = obj.text("recipesSummary").orEmpty(),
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

private fun JsonObject.text(name: String): String? {
    return (this[name] as? JsonPrimitive)?.contentOrNull
}

private fun JsonObject.number(name: String): Long? {
    val primitive = this[name] as? JsonPrimitive ?: return null
    return primitive.longOrNull ?: primitive.contentOrNull?.toLongOrNull()
}
