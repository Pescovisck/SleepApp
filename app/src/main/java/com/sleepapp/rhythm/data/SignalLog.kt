package com.sleepapp.rhythm.data

import com.sleepapp.rhythm.domain.Signals
import java.time.Duration
import java.time.Instant

/** Debug log of raw signals, kept for the last 14 nights so detection can be tuned. */
class SignalLog(private val dao: SignalDao) {
    suspend fun logSignals(s: Signals) {
        dao.deleteBefore(s.at.minus(RETENTION).toEpochMilli())
        dao.insert(SignalEntity(s.at.toEpochMilli(), s.screenOn, s.moving, s.dark, s.charging))
    }

    suspend fun exportSignalLog(): String = buildString {
        appendLine("time,screenOn,moving,dark,charging")
        dao.all().forEach {
            appendLine("${Instant.ofEpochMilli(it.atMillis)},${it.screenOn},${it.moving},${it.dark},${it.charging}")
        }
    }

    private companion object { val RETENTION: Duration = Duration.ofDays(14) }
}
