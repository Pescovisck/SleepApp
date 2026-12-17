package com.sleepapp.rhythm.ui

import com.sleepapp.rhythm.data.SessionRepository
import com.sleepapp.rhythm.data.SettingsRepository
import com.sleepapp.rhythm.domain.EnergyMarkers
import com.sleepapp.rhythm.domain.EnergyPoint
import com.sleepapp.rhythm.domain.SleepSession
import com.sleepapp.rhythm.domain.defaultWake
import com.sleepapp.rhythm.domain.energyAt
import com.sleepapp.rhythm.domain.energyDay
import com.sleepapp.rhythm.domain.energyMarkers
import com.sleepapp.rhythm.domain.sleepDebt
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

data class HomeState(
    val lastNight: SleepSession?,
    val debt: Duration,
    val curve: List<EnergyPoint>,
    val markers: EnergyMarkers,
    val nowLevel: Int,
    val wake: Instant,
)

/** Today's wake time is the end of last night's sleep if it ended today, otherwise 07:00. */
fun homeState(sessions: List<SleepSession>, need: Duration, now: Instant, zone: ZoneId): HomeState {
    val today = now.atZone(zone).toLocalDate()
    val last = sessions.maxByOrNull { it.end }
    val debt = sleepDebt(sessions, need, today, zone)
    val wake = last?.end?.takeIf { it.atZone(zone).toLocalDate() == today } ?: defaultWake(today, zone)
    return HomeState(last, debt, energyDay(wake, debt), energyMarkers(wake, debt), energyAt(wake, now, debt), wake)
}

class HomeViewModel(
    sessions: SessionRepository,
    settings: SettingsRepository,
    private val clock: () -> Instant,
    private val zone: ZoneId,
) {
    val state: Flow<HomeState> = combine(
        sessions.observeSince(clock().minus(Duration.ofDays(15))),
        settings.sleepNeed,
    ) { list, need -> homeState(list, need, clock(), zone) }
}
