package dev.gabs.foreverahwatcher.data.api

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

internal fun JsonElement.asObj(): JsonObject? = this as? JsonObject

internal fun JsonElement.asArr(): JsonArray? = this as? JsonArray

internal fun JsonObject.child(name: String): JsonElement? {
    val element = this[name] ?: return null
    if (element is JsonNull) return null
    return element
}

internal fun JsonObject.obj(name: String): JsonObject? = child(name) as? JsonObject

internal fun JsonObject.arr(name: String): JsonArray? = child(name) as? JsonArray

internal fun JsonObject.stringOrNull(name: String): String? {
    val primitive = child(name) as? JsonPrimitive ?: return null
    return primitive.content
}

internal fun JsonObject.longOrNull(name: String): Long? {
    val primitive = child(name) as? JsonPrimitive ?: return null
    val text = primitive.content.trim()
    if (text.isEmpty()) return null
    text.toLongOrNull()?.let { return it }
    return text.toDoubleOrNull()?.toLong()
}

internal fun JsonObject.doubleOrNull(name: String): Double? {
    val primitive = child(name) as? JsonPrimitive ?: return null
    return primitive.content.trim().toDoubleOrNull()
}

internal fun JsonObject.boolOrNull(name: String): Boolean? {
    val primitive = child(name) as? JsonPrimitive ?: return null
    return when (primitive.content.lowercase()) {
        "true" -> true
        "false" -> false
        else -> null
    }
}
