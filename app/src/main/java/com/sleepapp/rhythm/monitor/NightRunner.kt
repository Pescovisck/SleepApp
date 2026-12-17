package com.sleepapp.rhythm.monitor

import com.sleepapp.rhythm.data.SessionRepository
import com.sleepapp.rhythm.data.SettingsRepository
import com.sleepapp.rhythm.data.SignalLog
import com.sleepapp.rhythm.domain.DetectorConfig
import com.sleepapp.rhythm.domain.DetectorEvent
import com.sleepapp.rhythm.domain.Signals
import com.sleepapp.rhythm.domain.SleepDetector
import com.sleepapp.rhythm.domain.SleepSession
import com.sleepapp.rhythm.health.SleepSink
import com.sleepapp.rhythm.health.syncPending
import java.time.Instant

interface SignalSource {
    suspend fun sample(now: Instant): Signals
}

/**
 * Glue between the detector and storage: logs signals, saves finished nights,
 * persists detector state after every step (so a restart resumes), and syncs
 * to the sink. Every entry point is idempotent enough to be retried.
 */
class NightRunner private constructor(
    private val detector: SleepDetector,
    private val repo: SessionRepository,
    private val settings: SettingsRepository,
    private val sink: SleepSink,
    private val log: SignalLog,
    private val onSaved: suspend (SleepSession) -> Unit,
) {
    suspend fun tick(s: Signals): DetectorEvent? = step { detector.also { log.logSignals(s) }.onSignals(s) }

    suspend fun windowClosed(at: Instant): DetectorEvent? = step { detector.onWindowClosed(at) }

    suspend fun forceStart(at: Instant): DetectorEvent = step { detector.forceStart(at) }!!

    suspend fun forceEnd(at: Instant): DetectorEvent? = step { detector.forceEnd(at) }

    private suspend fun step(action: suspend () -> DetectorEvent?): DetectorEvent? {
        val event = action()
        if (event is DetectorEvent.Ended) {
            repo.save(event.session)
            syncPending(repo, sink)
            onSaved(event.session)
        }
        settings.saveDetectorState(detector.snapshot())
        return event
    }

    companion object {
        suspend fun create(
            config: DetectorConfig,
            newId: () -> String,
            repo: SessionRepository,
            settings: SettingsRepository,
            sink: SleepSink,
            log: SignalLog,
            onSaved: suspend (SleepSession) -> Unit = {},
        ): NightRunner {
            val restored = settings.loadDetectorState()
            val detector = if (restored != null) SleepDetector(config, newId, restored) else SleepDetector(config, newId)
            return NightRunner(detector, repo, settings, sink, log, onSaved)
        }
    }
}
