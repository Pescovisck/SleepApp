package com.sleepapp.rhythm.ui

import com.sleepapp.rhythm.domain.SleepSession
import java.time.Duration
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val clock = DateTimeFormatter.ofPattern("HH:mm")

fun formatDuration(d: Duration): String {
    val hours = d.toHours()
    val minutes = d.toMinutes() % 60
    return if (hours == 0L) "${minutes}m" else "%dh %02dm".format(hours, minutes)
}

fun formatClock(instant: java.time.Instant, zone: ZoneId): String = clock.format(instant.atZone(zone))

fun morningNotificationText(s: SleepSession, zone: ZoneId): String =
    "Slept ${formatDuration(s.duration)}, ${formatClock(s.start, zone)} to ${formatClock(s.end, zone)}. Tap to fix."
