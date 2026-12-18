package com.sleepapp.rhythm.domain

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

const val THREAD_DP_PER_HOUR = 28.0
private const val THREAD_MIN_HALF_WIDTH = 5.0
private const val THREAD_WIDTH_PER_LEVEL = 0.17

/** Vertical position in dp of [t] on a thread that starts at [windowStart]: real elapsed hours, so a 25 hour day is taller. */
fun threadY(windowStart: Instant, t: Instant): Double = Duration.between(windowStart, t).toMillis() / 3_600_000.0 * THREAD_DP_PER_HOUR

fun threadInstant(windowStart: Instant, y: Double): Instant = windowStart.plusMillis(Math.round(y / THREAD_DP_PER_HOUR * 3_600_000.0))

/** Half the thickness of the thread in dp: thin when energy is low, fat when it is high. */
fun threadHalfWidth(level: Int): Double = THREAD_MIN_HALF_WIDTH + THREAD_WIDTH_PER_LEVEL * level.coerceIn(0, 100)

/** The day under the upper third of the viewport, clamped to the window. */
fun threadFocusOffset(windowStart: Instant, scrollDp: Double, viewportDp: Double, today: LocalDate, zone: ZoneId): Int {
    val date = threadInstant(windowStart, scrollDp + viewportDp / 3.0).atZone(zone).toLocalDate()
    return ChronoUnit.DAYS.between(today, date).toInt().coerceIn(-WHEEL_DAYS_BACK, WHEEL_DAYS_AHEAD)
}

/** Every third local hour (00, 03, ... 21) in [from, to). */
fun threadHourMarks(from: Instant, to: Instant, zone: ZoneId): List<Instant> {
    val marks = mutableListOf<Instant>()
    var date = from.atZone(zone).toLocalDate()
    val last = to.atZone(zone).toLocalDate()
    while (!date.isAfter(last)) {
        for (h in 0..21 step 3) {
            val t = date.atTime(h, 0).atZone(zone).toInstant()
            if (!t.isBefore(from) && t.isBefore(to)) marks += t
        }
        date = date.plusDays(1)
    }
    return marks
}
