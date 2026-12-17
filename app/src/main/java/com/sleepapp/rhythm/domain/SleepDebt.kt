package com.sleepapp.rhythm.domain

import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId

private const val DEBT_WINDOW_DAYS = 14L

/**
 * Rolling sleep debt over the last 14 wake dates (today included). Nights are
 * grouped by the local date they ended on; nights with no record are skipped
 * and a long night never creates credit against other nights.
 */
fun sleepDebt(
    sessions: List<SleepSession>,
    need: Duration,
    today: LocalDate,
    zone: ZoneId,
): Duration {
    val oldest = today.minusDays(DEBT_WINDOW_DAYS - 1)
    return sessions
        .groupBy { it.end.atZone(zone).toLocalDate() }
        .filterKeys { it in oldest..today }
        .values
        .map { night -> night.fold(Duration.ZERO) { acc, s -> acc + s.duration } }
        .fold(Duration.ZERO) { acc, slept ->
            acc + (need - slept).let { if (it.isNegative) Duration.ZERO else it }
        }
}
