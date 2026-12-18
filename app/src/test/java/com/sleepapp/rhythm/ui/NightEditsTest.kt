package com.sleepapp.rhythm.ui

import com.sleepapp.rhythm.domain.SleepSession
import com.sleepapp.rhythm.domain.TimelineAxis
import com.sleepapp.rhythm.testing.FakeRepo
import com.sleepapp.rhythm.testing.FakeSink
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant

class NightEditsTest {
    private val start = Instant.parse("2026-12-16T22:00:00Z")
    private val axis = TimelineAxis(start, start.plus(Duration.ofHours(30)))

    @Test fun `y zero is the axis start`() = assertEquals(start, dragToInstant(axis, 0f, 72f))

    @Test fun `one hour of pixels is one hour`() =
        assertEquals(start.plus(Duration.ofHours(1)), dragToInstant(axis, 72f, 72f))

    @Test fun `half an hour of pixels is thirty minutes`() =
        assertEquals(start.plus(Duration.ofMinutes(30)), dragToInstant(axis, 36f, 72f))

    @Test fun `dragging above the top stays on the axis`() = assertEquals(start, dragToInstant(axis, -50f, 72f))

    private val night = SleepSession("n", Instant.parse("2026-12-16T23:00:00Z"), Instant.parse("2026-12-17T07:00:00Z"), SleepSession.Source.EDITED)

    @Test fun `saving a night writes it and syncs it once`() = runBlocking {
        val repo = FakeRepo(); val sink = FakeSink()
        saveNight(repo, sink, night)
        assertEquals(1, sink.writes)
        assertTrue(repo.pendingSync().isEmpty())
    }

    @Test fun `a failing health connect write keeps the night pending then retries`() = runBlocking {
        val repo = FakeRepo(); val sink = FakeSink().apply { failNext = true }
        saveNight(repo, sink, night)
        assertEquals(listOf("n"), repo.pendingSync().map { it.id })
        saveNight(repo, sink, night)
        assertTrue(repo.pendingSync().isEmpty())
    }
}
