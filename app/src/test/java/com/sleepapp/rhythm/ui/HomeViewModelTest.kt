package com.sleepapp.rhythm.ui

import com.sleepapp.rhythm.domain.SleepSession
import com.sleepapp.rhythm.domain.SleepSession.Source.AUTO
import com.sleepapp.rhythm.testing.FakeRepo
import com.sleepapp.rhythm.testing.FakeSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset

class HomeViewModelTest {
    private val utc = ZoneOffset.UTC
    private val now = Instant.parse("2026-12-17T10:00:00Z")
    private val need = Duration.ofHours(8)

    private fun night(id: String, endIso: String, hours: Long = 7): SleepSession {
        val end = Instant.parse(endIso)
        return SleepSession(id, end.minus(Duration.ofHours(hours)), end, AUTO)
    }

    @Test
    fun noHistoryShowsZeroDebtAndSevenAmAnchor() {
        val s = homeState(emptyList(), need, now, utc)
        assertNull(s.lastNight)
        assertEquals(Duration.ZERO, s.debt)
        assertEquals(Instant.parse("2026-12-17T07:00:00Z").plus(Duration.ofMinutes(210)), s.markers.peak)
        assertEquals(65, s.curve.size)
    }

    @Test
    fun homeUsesLatestSessionEndAsWake() {
        val s = homeState(listOf(night("a", "2026-12-17T06:32:00Z")), need, now, utc)
        assertEquals(Instant.parse("2026-12-17T06:32:00Z").plus(Duration.ofMinutes(210)), s.markers.peak)
        assertEquals("a", s.lastNight!!.id)
    }

    @Test
    fun staleSessionFromYesterdayFallsBackToDefaultWake() {
        val s = homeState(listOf(night("a", "2026-12-16T06:30:00Z")), need, now, utc)
        assertEquals(Instant.parse("2026-12-17T07:00:00Z").plus(Duration.ofMinutes(210)), s.markers.peak)
    }

    @Test
    fun debtShrinksCurvePeak() {
        val short = (0L..4L).map { night("n$it", "2026-12-${17 - it}T06:30:00Z", hours = 5) }
        val healthy = homeState(listOf(night("a", "2026-12-17T06:30:00Z", 8)), need, now, utc)
        val tired = homeState(short, need, now, utc)
        assertTrue(tired.debt > Duration.ZERO)
        assertTrue(tired.curve.maxOf { it.level } < healthy.curve.maxOf { it.level })
    }

    @Test
    fun viewModelEmitsStateFromRepositories() = runBlocking {
        val repo = FakeRepo().apply { save(night("a", "2026-12-17T06:32:00Z")) }
        val vm = HomeViewModel(repo, FakeSettings(), { now }, utc)
        assertEquals("a", vm.state.first().lastNight!!.id)
    }
}
