package dev.gabs.foreverahwatcher.ui

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

fun formatDataTime(snapshot: String?, checkedAtEpochMs: Long?, nowEpochMs: Long = System.currentTimeMillis()): String {
    val parsed = snapshot?.let { raw ->
        runCatching { Instant.parse(raw).toEpochMilli() }.getOrNull()
    }
    val epoch = parsed ?: checkedAtEpochMs
    if (epoch == null) return "No snapshot time yet"
    val zone = ZoneId.systemDefault()
    val whenChecked = Instant.ofEpochMilli(epoch).atZone(zone)
    val today = Instant.ofEpochMilli(nowEpochMs).atZone(zone).toLocalDate()
    val pattern = if (whenChecked.toLocalDate() == today) "HH:mm" else "d MMM yyyy HH:mm"
    val stamp = whenChecked.format(DateTimeFormatter.ofPattern(pattern))
    return if (parsed != null) "Snapshot $stamp" else "Checked $stamp"
}

fun formatSnapshotClock(snapshot: String?, checkedAtEpochMs: Long?): String {
    val parsed = snapshot?.let { raw ->
        runCatching { Instant.parse(raw).toEpochMilli() }.getOrNull()
    }
    val epoch = parsed ?: checkedAtEpochMs ?: return "—"
    val zone = ZoneId.systemDefault()
    val stamp = Instant.ofEpochMilli(epoch).atZone(zone)
    return stamp.format(DateTimeFormatter.ofPattern("HH:mm z"))
}

fun formatChecked(epochMs: Long?, nowEpochMs: Long = System.currentTimeMillis()): String {
    if (epochMs == null) return "Not checked yet"
    val zone = ZoneId.systemDefault()
    val whenChecked = Instant.ofEpochMilli(epochMs).atZone(zone)
    val today = Instant.ofEpochMilli(nowEpochMs).atZone(zone).toLocalDate()
    val pattern = if (whenChecked.toLocalDate() == today) "HH:mm" else "d MMM HH:mm"
    return "Checked ${whenChecked.format(DateTimeFormatter.ofPattern(pattern))}"
}
