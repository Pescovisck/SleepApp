package com.sleepapp.rhythm.ui

import com.sleepapp.rhythm.data.SessionRepository
import com.sleepapp.rhythm.data.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

class WheelViewModel(
    sessions: SessionRepository,
    private val settings: SettingsRepository,
    private val clock: () -> Instant,
    private val zone: ZoneId,
    ticks: Flow<Unit> = everyThirtySeconds(),
) {
    /** Re-read on every session change and tick, so a night in progress and the now dot stay current. */
    val state: Flow<WheelState> = combine(
        sessions.observeSince(clock().minus(Duration.ofDays(12))),
        settings.sleepNeed,
        settings.usualBedtime,
        ticks,
    ) { list, need, bedtime, _ -> Triple(list, need, bedtime) }
        .map { (list, need, bedtime) ->
            val asleep = settings.loadDetectorState()?.takeIf { it.asleep }?.sessionStart
            wheelState(list, need, clock(), zone, bedtime ?: LocalTime.of(23, 0), asleep)
        }
}
