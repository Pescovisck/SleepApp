package com.sleepapp.rhythm.ui

import com.sleepapp.rhythm.domain.SleepSession
import com.sleepapp.rhythm.data.SessionRepository
import com.sleepapp.rhythm.domain.TimelineAxis
import com.sleepapp.rhythm.health.SleepSink
import com.sleepapp.rhythm.health.syncPending
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

private val MAX_EDITED_NIGHT: Duration = Duration.ofHours(16)

/**
 * Applies new clock times to a night. The end keeps its calendar day; the start is
 * the latest matching time before it. Returns null for a night longer than 16 hours.
 */
fun adjustTimes(original: SleepSession, startTime: LocalTime, endTime: LocalTime, zone: ZoneId): SleepSession? {
    val endDate = original.end.atZone(zone).toLocalDate()
    val end = endDate.atTime(endTime).atZone(zone)
    var start = endDate.atTime(startTime).atZone(zone)
    if (!start.isBefore(end)) start = start.minusDays(1)
    if (Duration.between(start, end) > MAX_EDITED_NIGHT) return null
    val source = if (original.source == SleepSession.Source.MANUAL) original.source else SleepSession.Source.EDITED
    return original.copy(start = start.toInstant(), end = end.toInstant(), source = source)
}

/** Maps a vertical pixel offset on the timeline to a moment, staying inside the axis. */
fun dragToInstant(axis: TimelineAxis, yPx: Float, pxPerHour: Float): Instant {
    val minutes = (yPx / pxPerHour * 60f).toLong().coerceIn(0L, Duration.between(axis.start, axis.end).toMinutes())
    return axis.instantAt(minutes)
}

/** Stores a night and pushes it to Health Connect. If the push fails it stays pending for the next sync. */
suspend fun saveNight(repo: SessionRepository, sink: SleepSink, night: SleepSession) {
    repo.save(night)
    syncPending(repo, sink)
}
