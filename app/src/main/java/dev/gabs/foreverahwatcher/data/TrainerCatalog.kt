package dev.gabs.foreverahwatcher.data

import android.content.Context
import dev.gabs.foreverahwatcher.domain.TrainerSpot
import dev.gabs.foreverahwatcher.domain.TrainerUnlock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull

fun loadTrainerCatalog(context: Context): List<TrainerUnlock> {
    val raw = context.assets.open("profession-trainers.json").bufferedReader().use { it.readText() }
    return parseTrainerCatalog(raw)
}

fun parseTrainerCatalog(raw: String): List<TrainerUnlock> {
    val root = Json.parseToJsonElement(raw) as? JsonObject ?: return emptyList()
    return root.flatMap { (professionId, professionValue) ->
        val brackets = professionValue as? JsonObject ?: return@flatMap emptyList()
        brackets.mapNotNull { (bracketId, bracketValue) ->
            val obj = bracketValue as? JsonObject ?: return@mapNotNull null
            TrainerUnlock(
                professionId = professionId,
                bracketId = bracketId,
                thresholdLabel = obj.text("thresholdLabel") ?: return@mapNotNull null,
                alliance = (obj["alliance"] as? JsonObject)?.let(::parseSpot),
                horde = (obj["horde"] as? JsonObject)?.let(::parseSpot),
                both = (obj["both"] as? JsonObject)?.let(::parseSpot),
            )
        }
    }
}

private fun parseSpot(obj: JsonObject): TrainerSpot? {
    val name = obj.text("npcName") ?: return null
    val mapUrl = obj.text("mapUrl") ?: return null
    val x = obj.decimal("x") ?: return null
    val y = obj.decimal("y") ?: return null
    return TrainerSpot(
        npcName = name,
        zone = obj.text("zone").orEmpty(),
        subzone = obj.text("subzone").orEmpty(),
        x = x,
        y = y,
        mapUrl = mapUrl,
        note = obj.text("note"),
    )
}

private fun JsonObject.text(name: String): String? {
    return (this[name] as? JsonPrimitive)?.contentOrNull
}

private fun JsonObject.decimal(name: String): Double? {
    val primitive = this[name] as? JsonPrimitive ?: return null
    return primitive.doubleOrNull ?: primitive.contentOrNull?.toDoubleOrNull()
}
