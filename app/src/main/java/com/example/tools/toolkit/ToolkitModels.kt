package com.example.tools.toolkit

data class SubtitleCue(
    val startMs: Long,
    val endMs: Long,
    val text: String
)

fun createSrt(cues: List<SubtitleCue>): String {
    val validCues = cues
        .sortedBy(SubtitleCue::startMs)
        .filter { cue ->
            val text = cue.text.trim()
            text.isNotEmpty() && cue.startMs >= 0 && cue.endMs > cue.startMs
        }

    return validCues.mapIndexed { index, cue ->
        "${index + 1}\n${formatSrtTimestamp(cue.startMs)} --> ${formatSrtTimestamp(cue.endMs)}\n${cue.text.trim()}"
    }.joinToString(separator = "\n\n", postfix = if (validCues.isEmpty()) "" else "\n\n")
}

fun parseTimeToMillis(raw: String): Long? {
    val parts = raw.trim().split(':')
    if (parts.size !in 1..3) return null
    val seconds = parts.last().toDoubleOrNull() ?: return null
    if (!seconds.isFinite() || seconds < 0 || seconds >= 60 && parts.size > 1) return null
    val minutes = if (parts.size >= 2) parts[parts.lastIndex - 1].toLongOrNull() ?: return null else 0L
    val hours = if (parts.size == 3) parts[0].toLongOrNull() ?: return null else 0L
    if (minutes < 0 || hours < 0 || parts.size == 3 && minutes >= 60) return null
    val wholeSeconds = hours.toDouble() * 3600 + minutes.toDouble() * 60 + seconds
    if (wholeSeconds > Long.MAX_VALUE / 1000.0) return null
    return (wholeSeconds * 1000).toLong()
}

fun formatBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val units = listOf("KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var unit = -1
    while (value >= 1024 && unit < units.lastIndex) {
        value /= 1024
        unit++
    }
    return "%.1f %s".format(java.util.Locale.ROOT, value, units[unit])
}

private fun formatSrtTimestamp(milliseconds: Long): String {
    val hours = milliseconds / 3_600_000
    val minutes = (milliseconds % 3_600_000) / 60_000
    val seconds = (milliseconds % 60_000) / 1_000
    val millis = milliseconds % 1_000
    return "%02d:%02d:%02d,%03d".format(
        java.util.Locale.ROOT,
        hours,
        minutes,
        seconds,
        millis
    )
}
