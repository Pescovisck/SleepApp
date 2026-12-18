package com.sleepapp.rhythm.ui

import com.sleepapp.rhythm.domain.DetectorState
import com.sleepapp.rhythm.domain.SleepSession
import com.sleepapp.rhythm.domain.SleepSession.Source.AUTO
import com.sleepapp.rhythm.testing.FakeRepo
import com.sleepapp.rhythm.testing.FakeSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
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
        assertEquals(Instant.parse("2026-12-17T06:00:00Z").plus(Duration.ofMinutes(210)), s.markers.peak)
        assertTrue(s.wake.plus(Duration.ofMinutes(s.curve.last().minutesSinceWake.toLong())) >= s.axis.end)
    }

    @Test
    fun homeUsesLatestSessionEndAsWake() {
        val s = homeState(listOf(night("a", "2026-12-17T06:32:00Z")), need, now, utc)
        assertEquals(Instant.parse("2026-12-17T06:32:00Z").plus(Duration.ofMinutes(210)), s.markers.peak)
        assertEquals("a", s.lastNight!!.id)
    }

    @Test
    fun curveStaysAnchoredToTheShownNightAfterMidnight() {
        val after = Instant.parse("2026-12-18T01:00:00Z")
        val s = homeState(listOf(night("a", "2026-12-17T06:30:00Z")), need, after, utc)
        assertEquals(Instant.parse("2026-12-17T06:30:00Z"), s.wake)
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

    private val bedtime = LocalTime.of(23, 0)

    @Test
    fun recordedNightAnchorsTheAxisAnHourBeforeItsStart() {
        val s = homeState(listOf(night("a", "2026-12-17T06:32:00Z")), need, now, utc, bedtime)
        val recorded = s.night as NightBlock.Recorded
        assertEquals("a", recorded.session.id)
        assertEquals(Instant.parse("2026-12-16T18:00:00Z"), s.axis.start) // night 23:32 to 06:32
    }

    @Test
    fun emptyHistoryShowsAPlaceholderAtTheUsualBedtime() {
        val s = homeState(emptyList(), need, now, utc, bedtime)
        val missing = s.night as NightBlock.Missing
        assertEquals(Instant.parse("2026-12-16T23:00:00Z"), missing.placeholder.start)
        assertEquals(Duration.ofHours(7), missing.placeholder.duration)
        assertEquals(Instant.parse("2026-12-16T18:00:00Z"), s.axis.start)
        assertEquals(missing.placeholder.end, s.wake)
    }

    @Test
    fun nightOlderThanThirtySixHoursIsTreatedAsMissing() {
        val s = homeState(listOf(night("old", "2026-12-15T06:00:00Z")), need, now, utc, bedtime)
        assertTrue(s.night is NightBlock.Missing)
    }

    @Test
    fun whileAsleepTheBlockIsSleepingAndAnchorsOnItsStart() {
        val since = Instant.parse("2026-12-17T01:20:00Z")
        val s = homeState(emptyList(), need, now, utc, bedtime, sleepingSince = since)
        assertEquals(NightBlock.Sleeping(since), s.night)
        assertEquals(Instant.parse("2026-12-16T18:00:00Z"), s.axis.start)
        assertEquals(Instant.parse("2026-12-17T07:00:00Z"), s.wake)
    }

    @Test
    fun viewModelReadsTheDetectorStateAsSleeping() = runBlocking {
        val since = Instant.parse("2026-12-17T01:20:00Z")
        val settings = FakeSettings().apply { state = DetectorState(asleep = true, sessionStart = since) }
        val vm = HomeViewModel(FakeRepo(), settings, { now }, utc, flowOf(Unit))
        assertEquals(NightBlock.Sleeping(since), vm.state.first().night)
    }

    @Test
    fun tonightIsTheNextUsualBedtime() {
        assertEquals(Instant.parse("2026-12-17T23:00:00Z"), homeState(emptyList(), need, now, utc, bedtime).tonight)
        val late = Instant.parse("2026-12-17T23:30:00Z")
        assertEquals(Instant.parse("2026-12-18T23:00:00Z"), homeState(emptyList(), need, late, utc, bedtime).tonight)
    }

    @Test
    fun previewMovesTheWakeCurveAndHeaderWithTheDraggedNight() {
        val state = homeState(listOf(night("a", "2026-12-17T06:32:00Z")), need, now, utc, bedtime)
        val dragged = SleepSession("a", Instant.parse("2026-12-16T22:00:00Z"), Instant.parse("2026-12-17T08:00:00Z"), AUTO)
        val p = state.withPreview(dragged, now)
        assertEquals(dragged, (p.night as NightBlock.Recorded).session)
        assertEquals(dragged.end, p.wake)
        assertEquals(dragged.end.plus(Duration.ofMinutes(210)), p.markers.peak)
        assertEquals(state.axis, p.axis)
    }

    @Test
    fun previewDoesNothingWhileSleeping() {
        val since = Instant.parse("2026-12-17T01:20:00Z")
        val state = homeState(emptyList(), need, now, utc, bedtime, sleepingSince = since)
        val dragged = SleepSession("x", since, Instant.parse("2026-12-17T09:00:00Z"), AUTO)
        assertEquals(state, state.withPreview(dragged, now))
    }

    @Test
    fun theAxisDoesNotMoveWhenTheNightIsEditedWithinIt() {
        val first = homeState(listOf(night("a", "2026-12-17T06:32:00Z")), need, now, utc, bedtime)
        val edited = homeState(listOf(night("a", "2026-12-17T09:00:00Z", hours = 6)), need, now, utc, bedtime, previousAxis = first.axis)
        assertEquals(first.axis, edited.axis)
    }

    @Test
    fun theAxisFollowsANightMovedOutsideIt() {
        val first = homeState(listOf(night("a", "2026-12-17T06:32:00Z")), need, now, utc, bedtime)
        val moved = homeState(listOf(night("a", "2026-12-16T12:00:00Z", hours = 8)), need, now, utc, bedtime, previousAxis = first.axis)
        assertTrue(moved.axis.start < Instant.parse("2026-12-16T05:00:00Z"))
    }
}
