package com.sleepapp.rhythm.health

import com.sleepapp.rhythm.testing.FakeRepo
import com.sleepapp.rhythm.testing.FakeSink
import com.sleepapp.rhythm.domain.SleepSession
import com.sleepapp.rhythm.domain.SleepSession.Source
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant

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
