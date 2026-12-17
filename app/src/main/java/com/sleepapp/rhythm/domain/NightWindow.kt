package com.sleepapp.rhythm.domain

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

data class NightWindow(val start: Instant, val end: Instant)

private val WINDOW_BEFORE = Duration.ofHours(2)
private val WINDOW_AFTER = Duration.ofHours(12)
private const val MIN_NIGHTS_TO_LEARN = 3
private const val NIGHTS_CONSIDERED = 7
private const val MAX_STEP_MINUTES = 30L
private const val DAY_MINUTES = 1440
private const val HALF_DAY_MINUTES = 720

/**
 * The monitoring window for the night that begins on the evening of [eveningOf].
 * A bedtime before noon (e.g. 00:30) falls on the following calendar day.
 */
fun nightWindowFor(usualBedtime: LocalTime, eveningOf: LocalDate, zone: ZoneId): NightWindow {
    val bedDate = if (usualBedtime.isBefore(LocalTime.NOON)) eveningOf.plusDays(1) else eveningOf
    val bedtime = bedDate.atTime(usualBedtime).atZone(zone)
    return NightWindow(
        start = bedtime.minus(WINDOW_BEFORE).toInstant(),
        end = bedtime.plus(WINDOW_AFTER).toInstant(),
    )
}

/**
 * Nudges the usual bedtime toward the circular median start of recent detected
 * nights, by at most 30 minutes per call. Needs at least 3 AUTO/EDITED nights.
 */
fun learnBedtime(current: LocalTime, recent: List<SleepSession>, zone: ZoneId): LocalTime {
    val nights = recent
        .filter { it.source != SleepSession.Source.MANUAL }
        .sortedByDescending { it.start }
        .take(NIGHTS_CONSIDERED)
    if (nights.size < MIN_NIGHTS_TO_LEARN) return current

    val currentMinute = current.toSecondOfDay() / 60
    val deltas = nights.map {
        val minute = it.start.atZone(zone).toLocalTime().toSecondOfDay() / 60
        Math.floorMod(minute - currentMinute + HALF_DAY_MINUTES, DAY_MINUTES) - HALF_DAY_MINUTES
    }.sorted()
    val mid = deltas.size / 2
    val median = if (deltas.size % 2 == 1) deltas[mid] else (deltas[mid - 1] + deltas[mid]) / 2
    return current.plusMinutes(median.toLong().coerceIn(-MAX_STEP_MINUTES, MAX_STEP_MINUTES))
}

/** The window containing [now], or else the next one to open. Handles bedtimes after midnight. */
fun relevantWindow(now: Instant, usualBedtime: LocalTime, zone: ZoneId): NightWindow {
    val today = now.atZone(zone).toLocalDate()
    return (-1L..1L)
        .map { nightWindowFor(usualBedtime, today.plusDays(it), zone) }
        .sortedBy { it.start }
        .first { it.end.isAfter(now) }
}
