package com.sleepapp.rhythm.ui

import com.sleepapp.rhythm.data.SessionRepository
import com.sleepapp.rhythm.data.SettingsRepository
import com.sleepapp.rhythm.domain.EnergyMarkers
import com.sleepapp.rhythm.domain.EnergyPoint
import com.sleepapp.rhythm.domain.SleepSession
import com.sleepapp.rhythm.domain.TimelineAxis
import com.sleepapp.rhythm.domain.needsPlaceholder
import com.sleepapp.rhythm.domain.placeholderNight
import com.sleepapp.rhythm.domain.chooseAxis
import com.sleepapp.rhythm.domain.defaultWake
import com.sleepapp.rhythm.domain.energyAt
import com.sleepapp.rhythm.domain.energyCurve
import com.sleepapp.rhythm.domain.energyMarkers
import com.sleepapp.rhythm.domain.sleepDebt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.combine
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

/** What the timeline's night block shows. */
sealed interface NightBlock {
    data class Recorded(val session: SleepSession) : NightBlock
    data class Sleeping(val since: Instant) : NightBlock
    /** Nothing detected: a dashed stand-in the user can drag into place. */
    data class Missing(val placeholder: SleepSession) : NightBlock
}

data class HomeState(
    val lastNight: SleepSession?,
    val night: NightBlock,
    val axis: TimelineAxis,
    val debt: Duration,
    val curve: List<EnergyPoint>,
    val markers: EnergyMarkers,
    val nowLevel: Int,
    val wake: Instant,
    /** The next usual bedtime, shown as a faint marker further down the timeline. */
    val tonight: Instant,
)

/** The energy curve is anchored to the end of the night shown (07:00 after a sleep that is still running). */
fun homeState(
    sessions: List<SleepSession>,
    need: Duration,
    now: Instant,
    zone: ZoneId,
    usualBedtime: LocalTime = LocalTime.of(23, 0),
    sleepingSince: Instant? = null,
    previousAxis: TimelineAxis? = null,
): HomeState {
    val today = now.atZone(zone).toLocalDate()
    val last = sessions.maxByOrNull { it.end }
    val debt = sleepDebt(sessions, need, today, zone)
    val night = when {
        sleepingSince != null -> NightBlock.Sleeping(sleepingSince)
        needsPlaceholder(sessions, null, now) -> NightBlock.Missing(placeholderNight(now, usualBedtime, zone))
        else -> NightBlock.Recorded(last!!)
    }
    // The energy day starts when the night on screen ends, so the curve begins right under the block.
    val wake = when (night) {
        is NightBlock.Recorded -> night.session.end
        is NightBlock.Missing -> night.placeholder.end
        is NightBlock.Sleeping -> nextDefaultWake(night.since, zone)
    }
    val (nightStart, nightEnd) = when (night) {
        is NightBlock.Recorded -> night.session.start to night.session.end
        is NightBlock.Missing -> night.placeholder.start to night.placeholder.end
        is NightBlock.Sleeping -> night.since to maxOf(now, night.since.plus(Duration.ofHours(8)))
    }
    val axis = chooseAxis(previousAxis, nightStart, nightEnd, now, zone)
    var bed = today.atTime(usualBedtime).atZone(zone).toInstant()
    if (!bed.isAfter(now)) bed = today.plusDays(1).atTime(usualBedtime).atZone(zone).toInstant()
    return HomeState(
        last, night, axis, debt,
        energyCurve(wake, debt, axis.start, axis.end), energyMarkers(wake, debt), energyAt(wake, now, debt), wake, bed,
    )
}

/** The state as it will look if the night being dragged is released where it is now. */
fun HomeState.withPreview(session: SleepSession, now: Instant): HomeState {
    val shown = when (night) {
        is NightBlock.Sleeping -> return this
        is NightBlock.Missing -> NightBlock.Missing(session)
        is NightBlock.Recorded -> NightBlock.Recorded(session)
    }
    return copy(
        lastNight = session, night = shown, wake = session.end,
        curve = energyCurve(session.end, debt, axis.start, axis.end),
        markers = energyMarkers(session.end, debt),
        nowLevel = energyAt(session.end, now, debt),
    )
}

internal fun nextDefaultWake(after: Instant, zone: ZoneId): Instant {
    val date = after.atZone(zone).toLocalDate()
    val seven = defaultWake(date, zone)
    return if (seven.isAfter(after)) seven else defaultWake(date.plusDays(1), zone)
}

internal fun everyThirtySeconds(): Flow<Unit> = flow { while (true) { emit(Unit); delay(30_000) } }

class HomeViewModel(
    sessions: SessionRepository,
    private val settings: SettingsRepository,
    private val clock: () -> Instant,
    private val zone: ZoneId,
    ticks: Flow<Unit> = everyThirtySeconds(),
) {
    private var lastAxis: TimelineAxis? = null

    /** Re-read on every session change and tick so the now line and a running sleep stay current. */
    val state: Flow<HomeState> = combine(
        sessions.observeSince(clock().minus(Duration.ofDays(15))),
        settings.sleepNeed,
        settings.usualBedtime,
        ticks,
    ) { list, need, bedtime, _ -> Triple(list, need, bedtime) }
        .map { (list, need, bedtime) ->
            val asleep = settings.loadDetectorState()?.takeIf { it.asleep }?.sessionStart
            homeState(list, need, clock(), zone, bedtime ?: LocalTime.of(23, 0), asleep, lastAxis).also { lastAxis = it.axis }
        }
}
