package dev.gabs.foreverahwatcher.domain

const val UPDATE_CHECK_THROTTLE_MS = 30L * 60L * 1000L

data class AppRelease(
    val versionName: String,
    val tagName: String,
    val apkUrl: String,
    val apkSize: Long?,
    val notes: String?,
)

fun normalizeVersionTag(tag: String): String {
    return tag.trim().removePrefix("v").removePrefix("V")
}

fun parseVersionParts(raw: String): List<Int>? {
    val cleaned = normalizeVersionTag(raw)
    if (cleaned.isEmpty()) return null
    val parts = cleaned.split('.')
    if (parts.isEmpty() || parts.any { it.isEmpty() || it.any { ch -> !ch.isDigit() } }) return null
    return parts.map { it.toInt() }
}

fun compareVersions(left: String, right: String): Int? {
    val a = parseVersionParts(left) ?: return null
    val b = parseVersionParts(right) ?: return null
    val width = maxOf(a.size, b.size)
    for (index in 0 until width) {
        val delta = a.getOrElse(index) { 0 } - b.getOrElse(index) { 0 }
        if (delta != 0) return delta
    }
    return 0
}

fun isNewerVersion(remoteTag: String, localVersion: String): Boolean {
    val comparison = compareVersions(remoteTag, localVersion) ?: return false
    return comparison > 0
}

fun shouldCheckForUpdates(
    lastCheckEpochMs: Long?,
    nowEpochMs: Long,
    force: Boolean,
    throttleMs: Long = UPDATE_CHECK_THROTTLE_MS,
): Boolean {
    if (force) return true
    if (lastCheckEpochMs == null || lastCheckEpochMs <= 0L) return true
    return nowEpochMs - lastCheckEpochMs >= throttleMs
}

fun releaseNotesPreview(notes: String?, limit: Int = 140): String? {
    val text = notes?.trim()?.lineSequence()?.map { it.trim() }?.filter { it.isNotEmpty() }?.joinToString(" ")
        ?: return null
    if (text.isEmpty()) return null
    return if (text.length <= limit) text else text.take(limit - 1).trimEnd() + "…"
}
