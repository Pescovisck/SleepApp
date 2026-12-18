package com.sleepapp.rhythm.domain

import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

private val AXIS_LENGTH: Duration = Duration.ofHours(36)
private val MIN_NIGHT: Duration = Duration.ofMinutes(90)
private val MAX_NIGHT: Duration = Duration.ofHours(16)
private val PLACEHOLDER_LENGTH: Duration = Duration.ofHours(7)
private val MISSING_AFTER: Duration = Duration.ofHours(36)
private const val SNAP_MILLIS = 15 * 60 * 1000L

/** The visible stretch of time on the home timeline. */
data class TimelineAxis(val start: Instant, val end: Instant) {
    fun minutesFromStart(t: Instant): Long = Duration.between(start, t).toMinutes()
    fun instantAt(minutes: Long): Instant = start.plus(Duration.ofMinutes(minutes))
}

/**
 * Starts at 18:00 on the day before the night's middle, so the whole night shows with room to drag either
 * edge, and does not move while the night is being edited.
 */
fun timelineAxis(nightMiddle: Instant, zone: ZoneId): TimelineAxis {
    val start = nightMiddle.atZone(zone).toLocalDate().minusDays(1).atTime(18, 0).atZone(zone).toInstant()
    return TimelineAxis(start, start.plus(AXIS_LENGTH))
}

/** Rounds to the nearest quarter hour; exact midpoints round up. */
fun snapToQuarter(t: Instant): Instant {
    val ms = t.toEpochMilli()
    return Instant.ofEpochMilli(Math.floorDiv(ms + SNAP_MILLIS / 2, SNAP_MILLIS) * SNAP_MILLIS)
}

/** True when no night ended in the last 36 hours and none is in progress. */
fun needsPlaceholder(sessions: List<SleepSession>, sleepingSince: Instant?, now: Instant): Boolean =
    sleepingSince == null && sessions.none { it.end.isAfter(now.minus(MISSING_AFTER)) }

/** A 7 hour stand-in for last night, starting at the latest usual bedtime that leaves it ending by now. */
fun placeholderNight(now: Instant, usualBedtime: LocalTime, zone: ZoneId): SleepSession {
    var date = now.atZone(zone).toLocalDate()
    while (true) {
        val start = date.atTime(usualBedtime).atZone(zone).toInstant()
        if (!start.plus(PLACEHOLDER_LENGTH).isAfter(now)) {
            return SleepSession("manual-${start.toEpochMilli()}", start, start.plus(PLACEHOLDER_LENGTH), SleepSession.Source.MANUAL)
        }
        date = date.minusDays(1)
    }
}

private fun SleepSession.edited(start: Instant, end: Instant) = copy(
    start = start,
    end = end,
    source = if (source == SleepSession.Source.MANUAL) source else SleepSession.Source.EDITED,
)

/** Moves the start to the nearest quarter hour, keeping the night between 1 h 30 and 16 h. */
fun moveStart(night: SleepSession, proposed: Instant): SleepSession {
    val earliest = night.end.minus(MAX_NIGHT)
    val latest = night.end.minus(MIN_NIGHT)
    val start = snapToQuarter(proposed).coerceIn(earliest, latest)
    return night.edited(start, night.end)
}

/** Moves the end to the nearest quarter hour, keeping the night between 1 h 30 and 16 h and not after [now]. */
fun moveEnd(night: SleepSession, proposed: Instant, now: Instant): SleepSession {
    val earliest = night.start.plus(MIN_NIGHT)
    val latest = minOf(night.start.plus(MAX_NIGHT), now)
    val end = snapToQuarter(proposed).coerceIn(earliest, maxOf(earliest, latest))
    return night.edited(night.start, end)
}
