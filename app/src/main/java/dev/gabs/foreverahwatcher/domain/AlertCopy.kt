package dev.gabs.foreverahwatcher.domain

data class AlertCopy(
    val title: String,
    val text: String,
)

fun buildAlert(
    itemName: String,
    mode: TriggerMode,
    currentCopper: Long?,
    targetCopper: Long,
    matchUnits: Long,
    consecutiveHours: Int,
    soldLabel: String,
    houseLabel: String,
): AlertCopy {
    val modeWord = if (mode == TriggerMode.BUY) "Buy" else "Sell"
    val now = currentCopper?.let { formatCopper(it) } ?: "not listed"
    val text = buildString {
        append("Now ")
        append(now)
        append(" · target ")
        append(formatCopper(targetCopper))
        append('\n')
        append(matchPhrase(mode, matchUnits))
        append('\n')
        append(streakPhrase(consecutiveHours))
        append('\n')
        append(soldLabel)
        append('\n')
        append(houseLabel)
    }
    return AlertCopy(
        title = "$itemName · $modeWord target",
        text = text,
    )
}
