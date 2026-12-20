package dev.gabs.foreverahwatcher.data.api

import dev.gabs.foreverahwatcher.domain.AppRelease
import dev.gabs.foreverahwatcher.domain.normalizeVersionTag
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

fun parseGithubRelease(raw: String): AppRelease? {
    val root = runCatching { Json.parseToJsonElement(raw) as? JsonObject }.getOrNull() ?: return null
    val tag = root.text("tag_name") ?: return null
    val assets = root["assets"] as? JsonArray ?: return null
    val apk = assets.mapNotNull { it as? JsonObject }.firstOrNull { asset ->
        asset.text("name")?.endsWith(".apk", ignoreCase = true) == true
    } ?: return null
    val url = apk.text("browser_download_url") ?: return null
    return AppRelease(
        versionName = normalizeVersionTag(tag),
        tagName = tag,
        apkUrl = url,
        apkSize = apk.number("size"),
        notes = root.text("body"),
    )
}

private fun JsonObject.text(name: String): String? {
    return (this[name] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
}

private fun JsonObject.number(name: String): Long? {
    val primitive = this[name] as? JsonPrimitive ?: return null
    return primitive.longOrNull ?: primitive.contentOrNull?.toLongOrNull()
}
