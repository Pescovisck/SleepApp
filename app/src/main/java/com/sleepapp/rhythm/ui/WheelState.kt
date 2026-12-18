package com.sleepapp.rhythm.ui

import com.sleepapp.rhythm.domain.SleepSession
import com.sleepapp.rhythm.domain.WHEEL_DAYS_AHEAD
import com.sleepapp.rhythm.domain.WHEEL_DAYS_BACK
import com.sleepapp.rhythm.domain.sleepDebt
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** The night that ends on one day of the wheel. */
sealed interface DayNight {
    data class Recorded(val session: SleepSession) : DayNight
    data class Sleeping(val since: Instant) : DayNight
    /** Nothing detected on a past day: a dashed stand-in to drag into place. */
    data class Missing(val placeholder: SleepSession) : DayNight
    /** A night that has not happened yet, from the usual bedtime for the sleep need. Not editable. */
    data class Planned(val session: SleepSession) : DayNight
}

data class WheelDay(val offset: Int, val date: LocalDate, val night: DayNight, val wake: Instant)

data class WheelState(val days: List<WheelDay>, val debt: Duration, val now: Instant, val usualBedtime: LocalTime) {
    fun day(offset: Int): WheelDay = days.first { it.offset == offset }
}

private val PLACEHOLDER_LENGTH: Duration = Duration.ofHours(7)

/** Days from [WHEEL_DAYS_BACK] back to [WHEEL_DAYS_AHEAD] ahead, each with the night that ends on it. */
fun wheelState(
    sessions: List<SleepSession>,
    need: Duration,
    now: Instant,
    zone: ZoneId,
    usualBedtime: LocalTime,
    sleepingSince: Instant?,
): WheelState {
    val today = now.atZone(zone).toLocalDate()
    val days = (-WHEEL_DAYS_BACK..WHEEL_DAYS_AHEAD).map { offset ->
        val date = today.plusDays(offset.toLong())
        val recorded = sessions.filter { it.end.atZone(zone).toLocalDate() == date }.maxByOrNull { it.end }
        val bed = date.minusDays(1).atTime(usualBedtime).atZone(zone).toInstant()
        val placeholder = SleepSession("manual-${bed.toEpochMilli()}", bed, bed.plus(PLACEHOLDER_LENGTH), SleepSession.Source.MANUAL)
        val night: DayNight = when {
            recorded != null -> DayNight.Recorded(recorded)
            offset == 0 && sleepingSince != null -> DayNight.Sleeping(sleepingSince)
            offset < 0 || (offset == 0 && !placeholder.end.isAfter(now)) -> DayNight.Missing(placeholder)
            else -> DayNight.Planned(SleepSession("planned-${bed.toEpochMilli()}", bed, bed.plus(need), SleepSession.Source.MANUAL))
        }
        val wake = when (night) {
            is DayNight.Recorded -> night.session.end
            is DayNight.Missing -> night.placeholder.end
            is DayNight.Planned -> night.session.end
            is DayNight.Sleeping -> nextDefaultWake(night.since, zone)
        }
        WheelDay(offset, date, night, wake)
    }
    return WheelState(days, sleepDebt(sessions, need, today, zone), now, usualBedtime)
}
