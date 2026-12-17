package com.sleepapp.rhythm.health

import com.sleepapp.rhythm.data.SessionRepository
import com.sleepapp.rhythm.domain.SleepSession
import com.sleepapp.rhythm.domain.SleepSession.Source
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant

private class FakeRepo : SessionRepository {
    val sessions = linkedMapOf<String, SleepSession>()
    val synced = mutableSetOf<String>()
    override suspend fun save(s: SleepSession) { sessions[s.id] = s; synced.remove(s.id) }
    override suspend fun delete(id: String) { sessions.remove(id); synced.remove(id) }
    override fun observeSince(from: Instant): Flow<List<SleepSession>> = flowOf(sessions.values.toList())
    override suspend fun pendingSync() = sessions.values.filter { it.id !in synced }
    override suspend fun markSynced(id: String) { synced += id }
}

private class FakeSink(var permitted: Boolean = true) : SleepSink {
    val stored = linkedMapOf<String, SleepSession>() // keyed by id, like Health Connect's clientRecordId
    var writes = 0
    var failNext = false
    override suspend fun hasPermission() = permitted
    override suspend fun write(s: SleepSession) {
        if (failNext) { failNext = false; throw IllegalStateException("boom") }
        writes++; stored[s.id] = s
    }
    override suspend fun delete(id: String) { stored.remove(id) }
}

class SyncPendingTest {
    private val t = Instant.parse("2026-12-16T23:00:00Z")
    private fun session(id: String, source: Source = Source.AUTO) =
        SleepSession(id, t, t.plus(Duration.ofHours(7)), source)

    @Test
    fun syncWritesPendingAndMarksSynced() = runBlocking {
        val repo = FakeRepo().apply { save(session("a")); save(session("b")) }
        val sink = FakeSink()
        assertEquals(2, syncPending(repo, sink))
        assertEquals(setOf("a", "b"), sink.stored.keys)
        assertTrue(repo.pendingSync().isEmpty())
    }

    @Test
    fun syncWithoutPermissionWritesNothingAndKeepsPending() = runBlocking {
        val repo = FakeRepo().apply { save(session("a")) }
        val sink = FakeSink(permitted = false)
        assertEquals(0, syncPending(repo, sink))
        assertEquals(0, sink.writes)
        assertEquals(1, repo.pendingSync().size)
        sink.permitted = true
        assertEquals(1, syncPending(repo, sink)) // permission returns: written once
    }

    @Test
    fun syncRetryDoesNotDuplicate() = runBlocking {
        val repo = FakeRepo().apply { save(session("a")) }
        val sink = FakeSink()
        syncPending(repo, sink)
        assertEquals(0, syncPending(repo, sink))
        assertEquals(1, sink.writes)
    }

    @Test
    fun editedSessionIsRewrittenWithSameId() = runBlocking {
        val repo = FakeRepo().apply { save(session("a")) }
        val sink = FakeSink()
        syncPending(repo, sink)
        repo.save(session("a", Source.EDITED))
        assertEquals(1, syncPending(repo, sink))
        assertEquals(1, sink.stored.size)
        assertEquals(Source.EDITED, sink.stored.getValue("a").source)
    }

    @Test
    fun writeFailureLeavesSessionPending() = runBlocking {
        val repo = FakeRepo().apply { save(session("a")); save(session("b")) }
        val sink = FakeSink().apply { failNext = true }
        assertEquals(1, syncPending(repo, sink)) // "a" failed, "b" still went through
        assertEquals(listOf("a"), repo.pendingSync().map { it.id })
    }
}
