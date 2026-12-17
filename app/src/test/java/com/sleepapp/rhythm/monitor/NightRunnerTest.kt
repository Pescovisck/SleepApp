package com.sleepapp.rhythm.monitor

import com.sleepapp.rhythm.data.SignalLog
import com.sleepapp.rhythm.domain.DetectorConfig
import com.sleepapp.rhythm.domain.DetectorEvent
import com.sleepapp.rhythm.domain.Signals
import com.sleepapp.rhythm.domain.SleepDetector
import com.sleepapp.rhythm.testing.FakeRepo
import com.sleepapp.rhythm.testing.FakeSettings
import com.sleepapp.rhythm.testing.FakeSignalDao
import com.sleepapp.rhythm.testing.FakeSink
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant

class NightRunnerTest {
    private val t0 = Instant.parse("2026-12-16T23:00:00Z")
    private fun at(min: Long) = t0.plus(Duration.ofMinutes(min))
    private val repo = FakeRepo()
    private val settings = FakeSettings()
    private val sink = FakeSink()
    private val dao = FakeSignalDao()
    private var ids = 0

    private suspend fun runner() =
        NightRunner.create(DetectorConfig(), { "id${ids++}" }, repo, settings, sink, SignalLog(dao))

    private fun quiet(min: Long, screenOn: Boolean = false) = Signals(at(min), screenOn, false, true, false)

    private suspend fun NightRunner.quietNight(from: Long, to: Long) = (from..to).forEach { tick(quiet(it)) }

    @Test
    fun tickSavesSessionWhenDetectorEnds() = runBlocking {
        val r = runner()
        r.quietNight(0, 420)
        listOf(421L, 422L, 423L).forEach { r.tick(quiet(it, screenOn = true)) }
        val saved = repo.sessions.values.single()
        assertEquals(at(0), saved.start)
        assertEquals(at(421), saved.end)
    }

    @Test
    fun tickPersistsStateEveryTick() = runBlocking {
        val r = runner()
        r.tick(quiet(0))
        assertEquals(at(0), settings.state!!.quietSince)
        r.tick(quiet(1))
        assertEquals(at(1), settings.state!!.lastSignalAt)
    }

    @Test
    fun restartRestoresStateAndEndsAtLastSignal() = runBlocking {
        runner().quietNight(0, 240)              // process dies here, phone off
        val restarted = runner()                 // new process restores saved state
        restarted.tick(quiet(600, screenOn = true)) // first signal 6 hours later
        val saved = repo.sessions.values.single()
        assertEquals(at(0), saved.start)
        assertEquals(at(240), saved.end)         // never at 09:00
    }

    @Test
    fun finishedSessionIsSyncedImmediatelyWhenPermitted() = runBlocking {
        val r = runner()
        r.quietNight(0, 300)
        r.windowClosed(at(301))
        assertEquals(1, sink.stored.size)
        assertTrue(repo.pendingSync().isEmpty())
    }

    @Test
    fun finishedSessionStaysPendingWithoutPermission() = runBlocking {
        sink.permitted = false
        val r = runner()
        r.quietNight(0, 300)
        r.windowClosed(at(301))
        assertEquals(0, sink.stored.size)
        assertEquals(1, repo.pendingSync().size)
    }

    @Test
    fun signalsLoggedEveryTick() = runBlocking {
        val r = runner()
        r.quietNight(0, 4)
        assertEquals(5, dao.rows.size)
    }

    @Test
    fun manualStartAndEndSavesShortSession() = runBlocking {
        val r = runner()
        assertNotNull(r.forceStart(at(0)))
        r.forceEnd(at(45))
        assertEquals(Duration.ofMinutes(45), repo.sessions.values.single().duration)
    }

    @Test
    fun onSavedIsCalledOnceForFinishedSession() = runBlocking {
        val saved = mutableListOf<com.sleepapp.rhythm.domain.SleepSession>()
        val r = NightRunner.create(
            DetectorConfig(), { "id${ids++}" }, repo, settings, sink, SignalLog(dao),
            onSaved = { saved += it },
        )
        r.quietNight(0, 300)
        r.windowClosed(at(301))
        assertEquals(1, saved.size)
        assertEquals(at(301), saved.single().end)
    }
}
