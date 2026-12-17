package com.sleepapp.rhythm.ui

import com.sleepapp.rhythm.domain.SleepSession
import java.time.Duration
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
    return original.copy(start = start.toInstant(), end = end.toInstant(), source = SleepSession.Source.EDITED)
}
