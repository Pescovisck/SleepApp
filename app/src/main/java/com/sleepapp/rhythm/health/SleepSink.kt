package com.sleepapp.rhythm.health

import com.sleepapp.rhythm.data.SessionRepository
import com.sleepapp.rhythm.domain.SleepSession
import kotlinx.coroutines.CancellationException

/** Where finished nights are published (Health Connect on a real device). */
interface SleepSink {
    suspend fun hasPermission(): Boolean
    /** Must be idempotent per session id: writing the same id again replaces the earlier record. */
    suspend fun write(s: SleepSession)
    suspend fun delete(id: String)
}

/**
 * Writes every not-yet-synced session. Without permission nothing is written and
 * everything stays pending. A failed write leaves that session pending for next time.
 * Returns how many sessions were written.
 */
suspend fun syncPending(repo: SessionRepository, sink: SleepSink): Int {
    if (!sink.hasPermission()) return 0
    var written = 0
    for (s in repo.pendingSync()) {
        try {
            sink.write(s)
            repo.markSynced(s.id)
            written++
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // leave pending; retried on the next sync
        }
    }
    return written
}
