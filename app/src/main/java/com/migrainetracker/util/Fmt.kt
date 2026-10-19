package com.migrainetracker.util

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

object Fmt {
    private val dateTime = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
    private val date = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
    private val time = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)

    fun dateTime(millis: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        dateTime.format(Instant.ofEpochMilli(millis).atZone(zone))

    fun date(millis: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        date.format(Instant.ofEpochMilli(millis).atZone(zone))

    fun time(millis: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        time.format(Instant.ofEpochMilli(millis).atZone(zone))

    fun duration(millis: Long?): String {
        if (millis == null) return "—"
        val totalMin = millis / 60_000
        val d = totalMin / (60 * 24)
        val h = (totalMin / 60) % 24
        val m = totalMin % 60
        return when {
            d > 0 -> "${d}d ${h}h"
            h > 0 -> "${h}h ${m}m"
            else -> "${m}m"
        }
    }

    fun oneDecimal(v: Double?): String = if (v == null || v.isNaN()) "—" else String.format(Locale.getDefault(), "%.1f", v)

    fun percent(part: Int, total: Int): String = if (total == 0) "0%" else "${(part * 100.0 / total).toInt()}%"

    fun severityLabel(severity: Int): String = when (severity) {
        in 1..3 -> "Mild"
        in 4..6 -> "Moderate"
        in 7..8 -> "Severe"
        else -> "Extreme"
    }
}
