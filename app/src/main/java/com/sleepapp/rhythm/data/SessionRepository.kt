package com.sleepapp.rhythm.data

import com.sleepapp.rhythm.domain.SleepSession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant

interface SessionRepository {
    /** Saving always marks the session as not yet synced to Health Connect. */
    suspend fun save(s: SleepSession)
    suspend fun delete(id: String)
    fun observeSince(from: Instant): Flow<List<SleepSession>>
    suspend fun pendingSync(): List<SleepSession>
    suspend fun markSynced(id: String)
}

class RoomSessionRepository(
    private val dao: SessionDao,
    private val now: () -> Instant = Instant::now,
) : SessionRepository {
    override suspend fun save(s: SleepSession) = dao.upsert(
        SessionEntity(s.id, s.start.toEpochMilli(), s.end.toEpochMilli(), s.source.name, null),
    )

    override suspend fun delete(id: String) = dao.delete(id)

    override fun observeSince(from: Instant): Flow<List<SleepSession>> =
        dao.observeSince(from.toEpochMilli()).map { list -> list.map { it.toDomain() } }

    override suspend fun pendingSync(): List<SleepSession> = dao.pending().map { it.toDomain() }

    override suspend fun markSynced(id: String) = dao.markSynced(id, now().toEpochMilli())

    private fun SessionEntity.toDomain() = SleepSession(
        id, Instant.ofEpochMilli(startMillis), Instant.ofEpochMilli(endMillis),
        SleepSession.Source.valueOf(source),
    )
}
