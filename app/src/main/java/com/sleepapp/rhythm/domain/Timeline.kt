package com.sleepapp.rhythm.domain

import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

private val AXIS_LENGTH: Duration = Duration.ofHours(36)
private val MIN_NIGHT: Duration = Duration.ofMinutes(90)
private val MAX_NIGHT: Duration = Duration.ofHours(16)
private val PLACEHOLDER_LENGTH: Duration = Duration.ofHours(7)
private val AHEAD: Duration = Duration.ofHours(26)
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

/** Grows [axis] just enough that the night has an hour of room above it and an hour below it. */
fun fitAxis(axis: TimelineAxis, nightStart: Instant, nightEnd: Instant, zone: ZoneId): TimelineAxis {
    val start = if (nightStart.isBefore(axis.start.plus(Duration.ofHours(1)))) {
        nightStart.atZone(zone).truncatedTo(java.time.temporal.ChronoUnit.HOURS).toInstant().minus(Duration.ofHours(1))
    } else axis.start
    val end = if (nightEnd.isAfter(axis.end.minus(Duration.ofHours(1)))) nightEnd.plus(Duration.ofHours(6)) else axis.end
    return TimelineAxis(minOf(start, axis.start), maxOf(end, axis.end))
}

/**
 * The axis to show. The previous one is kept while the night and "now" still fit in it, so editing a night
 * never makes the whole timeline jump to another day; otherwise a fresh one is built around the night.
 */
fun chooseAxis(previous: TimelineAxis?, nightStart: Instant, nightEnd: Instant, now: Instant, zone: ZoneId): TimelineAxis {
    val base = if (previous != null &&
        !nightStart.isBefore(previous.start.plus(Duration.ofHours(1))) &&
        !nightEnd.isAfter(previous.end.minus(Duration.ofHours(1))) &&
        !now.isBefore(previous.start)
    ) previous else {
        val middle = nightStart.plus(Duration.between(nightStart, nightEnd).dividedBy(2))
        fitAxis(timelineAxis(middle, zone), nightStart, nightEnd, zone)
    }
    return reachPastNow(base, now, zone)
}

/** Lets the axis grow at the bottom only (so nothing shifts) until it covers the rest of the day and the night after. */
private fun reachPastNow(axis: TimelineAxis, now: Instant, zone: ZoneId): TimelineAxis {
    val needed = now.plus(AHEAD).atZone(zone).truncatedTo(java.time.temporal.ChronoUnit.HOURS).toInstant()
    val wanted = if (needed.isBefore(now.plus(AHEAD))) needed.plus(Duration.ofHours(1)) else needed
    return if (wanted.isAfter(axis.end)) TimelineAxis(axis.start, wanted) else axis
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
    if (latest.isBefore(earliest)) return night // no room: the end can never be later than now
    val end = snapToQuarter(proposed).coerceIn(earliest, latest)
    return night.edited(night.start, end)
}
