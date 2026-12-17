package com.sleepapp.rhythm.domain

import java.time.Duration
import java.time.Instant

data class Signals(
    val at: Instant,
    val screenOn: Boolean,
    val moving: Boolean,
    val dark: Boolean,
    val charging: Boolean,
)

data class DetectorConfig(
    val startQuiet: Duration = Duration.ofMinutes(20),
    val startQuietCharging: Duration = Duration.ofMinutes(10),
    val wakeScreen: Duration = Duration.ofMinutes(2),
    val wakeMoving: Duration = Duration.ofMinutes(5),
    val wakeLight: Duration = Duration.ofMinutes(30),
    val maxGap: Duration = Duration.ofMinutes(30),
    val maxSession: Duration = Duration.ofHours(12),
    val minSession: Duration = Duration.ofMinutes(90),
)

sealed interface DetectorEvent {
    data class Started(val at: Instant) : DetectorEvent
    data class Ended(val session: SleepSession) : DetectorEvent
    data class Discarded(val start: Instant, val end: Instant) : DetectorEvent
}

/** Everything the detector needs to resume after the process dies. */
data class DetectorState(
    val asleep: Boolean = false,
    val manual: Boolean = false,
    val quietSince: Instant? = null,
    val sessionStart: Instant? = null,
    val lastSignalAt: Instant? = null,
    val screenSince: Instant? = null,
    val movingSince: Instant? = null,
    val lightSince: Instant? = null,
) {
    fun encode(): String = listOf(
        asleep, manual, quietSince, sessionStart, lastSignalAt, screenSince, movingSince, lightSince,
    ).joinToString("|") { it?.toString() ?: "" }

    companion object {
        val AWAKE = DetectorState()

        fun decode(text: String): DetectorState {
            val p = text.split("|")
            require(p.size == 8) { "bad detector state" }
            fun t(i: Int) = p[i].ifEmpty { null }?.let(Instant::parse)
            return DetectorState(p[0].toBoolean(), p[1].toBoolean(), t(2), t(3), t(4), t(5), t(6), t(7))
        }
    }
}

/**
 * Turns one-per-minute phone signals into sleep sessions. Pure and clock-free:
 * time only comes from the signals, so it can be replayed in tests.
 */
class SleepDetector(
    private val config: DetectorConfig,
    private val newId: () -> String,
    initial: DetectorState = DetectorState.AWAKE,
) {
    private var state = initial

    fun snapshot(): DetectorState = state

    fun onSignals(s: Signals): DetectorEvent? {
        var event: DetectorEvent? = null
        val last = state.lastSignalAt
        if (last != null && Duration.between(last, s.at) > config.maxGap) {
            event = if (state.asleep) finish(last, forced = false) else null
            state = DetectorState.AWAKE
        }
        state = state.copy(lastSignalAt = s.at)
        val next = if (state.asleep) whileAsleep(s) else whileAwake(s)
        return event ?: next
    }

    private fun whileAwake(s: Signals): DetectorEvent? {
        val quiet = !s.screenOn && !s.moving && s.dark
        if (!quiet) {
            state = state.copy(quietSince = null)
            return null
        }
        val since = state.quietSince ?: s.at
        val needed = if (s.charging) config.startQuietCharging else config.startQuiet
        if (Duration.between(since, s.at) >= needed) {
            state = state.copy(asleep = true, manual = false, sessionStart = since, quietSince = null)
            return DetectorEvent.Started(s.at)
        }
        state = state.copy(quietSince = since)
        return null
    }

    private fun whileAsleep(s: Signals): DetectorEvent? {
        val start = state.sessionStart!!
        val screen = if (s.screenOn) state.screenSince ?: s.at else null
        val moving = if (s.moving) state.movingSince ?: s.at else null
        val light = if (!s.dark) state.lightSince ?: s.at else null
        state = state.copy(screenSince = screen, movingSince = moving, lightSince = light)

        val ends = listOfNotNull(
            screen?.takeIf { Duration.between(it, s.at) >= config.wakeScreen },
            moving?.takeIf { Duration.between(it, s.at) >= config.wakeMoving },
            light?.takeIf { Duration.between(it, s.at) >= config.wakeLight },
            start.plus(config.maxSession).takeIf { !s.at.isBefore(it) },
        )
        return ends.minOrNull()?.let { finish(it, forced = false) }
    }

    fun forceStart(at: Instant): DetectorEvent {
        state = state.copy(
            asleep = true, manual = true, sessionStart = at, quietSince = null,
            screenSince = null, movingSince = null, lightSince = null,
        )
        return DetectorEvent.Started(at)
    }

    fun forceEnd(at: Instant): DetectorEvent? = if (state.asleep) finish(at, forced = true) else null

    fun onWindowClosed(at: Instant): DetectorEvent? =
        if (state.asleep) finish(at, forced = false) else {
            state = state.copy(quietSince = null)
            null
        }

    private fun finish(end: Instant, forced: Boolean): DetectorEvent {
        val start = state.sessionStart!!
        val manual = state.manual || forced
        state = DetectorState.AWAKE.copy(lastSignalAt = state.lastSignalAt)
        val tooShort = Duration.between(start, end) < (if (manual) Duration.ofSeconds(1) else config.minSession)
        return if (tooShort) {
            DetectorEvent.Discarded(start, end)
        } else {
            val source = if (manual) SleepSession.Source.MANUAL else SleepSession.Source.AUTO
            DetectorEvent.Ended(SleepSession(newId(), start, end, source))
        }
    }
}
