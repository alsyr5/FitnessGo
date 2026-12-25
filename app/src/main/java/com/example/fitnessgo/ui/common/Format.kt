package com.example.fitnessgo.ui.common

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** "1 exercise" / "2 exercises" without repeating plural rules at every call site. */
fun countLabel(count: Int, singular: String, plural: String = "${singular}s"): String =
    "$count ${if (count == 1) singular else plural}"

/** Formats an epoch timestamp in the device zone and locale. */
fun formatTime(millis: Long, pattern: String = "HH:mm", zone: ZoneId = ZoneId.systemDefault()): String =
    DateTimeFormatter.ofPattern(pattern, Locale.getDefault())
        .format(Instant.ofEpochMilli(millis).atZone(zone))

/** Formats a remote ISO timestamp, leaving malformed input untouched. */
fun formatTimestamp(
    value: String, pattern: String = "d MMM yyyy, HH:mm", zone: ZoneId = ZoneId.systemDefault()
): String = runCatching {
    DateTimeFormatter.ofPattern(pattern, Locale.getDefault()).format(Instant.parse(value).atZone(zone))
}.getOrDefault(value)
