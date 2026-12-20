package dev.gabs.foreverahwatcher.data

import android.content.Context
import dev.gabs.foreverahwatcher.domain.TrainerSpot
import dev.gabs.foreverahwatcher.domain.TrainerUnlock
import dev.gabs.foreverahwatcher.domain.UnlockKind
import dev.gabs.foreverahwatcher.domain.inferUnlockKind
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull

private val TRAINER_META_KEYS = setOf("source", "mapImageSize")

private val BRACKET_ALIASES = mapOf(
    "journeyman75" to "75-150",
    "expert150" to "150-225",
    "artisan225" to "225-300",
    "75-150" to "75-150",
    "150-225" to "150-225",
    "225-300" to "225-300",
)

private val THRESHOLD_LABELS = mapOf(
    "75-150" to "Unlock Journeyman (lvl 75)",
    "150-225" to "Unlock Expert (lvl 150)",
    "225-300" to "Unlock Artisan (lvl 225)",
)

fun loadTrainerCatalog(context: Context): List<TrainerUnlock> {
    val raw = context.assets.open("profession-trainers.json").bufferedReader().use { it.readText() }
    return parseTrainerCatalog(raw)
}

fun parseTrainerCatalog(raw: String): List<TrainerUnlock> {
    val root = Json.parseToJsonElement(raw) as? JsonObject ?: return emptyList()
    return root.flatMap { (professionId, professionValue) ->
        if (professionId in TRAINER_META_KEYS) return@flatMap emptyList()
        val brackets = professionValue as? JsonObject ?: return@flatMap emptyList()
        brackets.mapNotNull { (rawBracketId, bracketValue) ->
            val obj = bracketValue as? JsonObject ?: return@mapNotNull null
            val bracketId = BRACKET_ALIASES[rawBracketId] ?: return@mapNotNull null
            TrainerUnlock(
                professionId = professionId,
                bracketId = bracketId,
                thresholdLabel = obj.text("thresholdLabel") ?: THRESHOLD_LABELS.getValue(bracketId),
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
    val subzone = obj.text("subzone").orEmpty()
    val note = obj.text("note")
    return TrainerSpot(
        npcName = name,
        zone = obj.text("zone").orEmpty(),
        subzone = subzone,
        x = x,
        y = y,
        mapUrl = mapUrl,
        note = note,
        kind = inferUnlockKind(subzone, note),
    )
}

private fun JsonObject.text(name: String): String? {
    return (this[name] as? JsonPrimitive)?.contentOrNull
}

private fun JsonObject.decimal(name: String): Double? {
    val primitive = this[name] as? JsonPrimitive ?: return null
    return primitive.doubleOrNull ?: primitive.contentOrNull?.toDoubleOrNull()
}
