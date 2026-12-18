package com.sleepapp.rhythm.ui

import com.sleepapp.rhythm.domain.SleepSession
import com.sleepapp.rhythm.domain.SleepSession.Source.AUTO
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

class WheelStateTest {
    private val utc = ZoneOffset.UTC
    private val now = Instant.parse("2026-12-18T14:00:00Z")
    private val bedtime = LocalTime.of(23, 0)
    private val need = Duration.ofHours(8)

    private fun night(id: String, start: String, end: String) =
        SleepSession(id, Instant.parse(start), Instant.parse(end), AUTO)

    private fun state(sessions: List<SleepSession>, at: Instant = now, sleeping: Instant? = null) =
        wheelState(sessions, need, at, utc, bedtime, sleeping)

    @Test fun `the window runs seven days back to two ahead`() {
        val s = state(emptyList())
        assertEquals((-7..2).toList(), s.days.map { it.offset })
        assertEquals(LocalDate.of(2026, 12, 18), s.day(0).date)
        assertEquals(LocalDate.of(2026, 12, 11), s.day(-7).date)
    }

    @Test fun `a night that ended today is recorded and sets the wake`() {
        val n = night("a", "2026-12-17T23:30:00Z", "2026-12-18T07:00:00Z")
        val d = state(listOf(n)).day(0)
        assertEquals(DayNight.Recorded(n), d.night)
        assertEquals(n.end, d.wake)
    }

    @Test fun `the later of two nights ending on the same date wins`() {
        val nap = night("nap", "2026-12-18T01:00:00Z", "2026-12-18T02:00:00Z")
        val main = night("main", "2026-12-18T03:00:00Z", "2026-12-18T09:00:00Z")
        assertEquals(DayNight.Recorded(main), state(listOf(nap, main)).day(0).night)
    }

    @Test fun `a night ending exactly at midnight belongs to the new date`() {
        val n = night("a", "2026-12-17T16:00:00Z", "2026-12-18T00:00:00Z")
        assertEquals(DayNight.Recorded(n), state(listOf(n)).day(0).night)
        assertTrue(state(listOf(n)).day(-1).night is DayNight.Missing)
    }

    @Test fun `a past day without a night is a seven hour placeholder from the evening before`() {
        val missing = state(emptyList()).day(-2).night as DayNight.Missing
        assertEquals(Instant.parse("2026-12-15T23:00:00Z"), missing.placeholder.start)
        assertEquals(Duration.ofHours(7), missing.placeholder.duration)
    }

    @Test fun `tomorrow is planned from the usual bedtime for the sleep need`() {
        val d = state(emptyList()).day(1)
        val planned = d.night as DayNight.Planned
        assertEquals(Instant.parse("2026-12-18T23:00:00Z"), planned.session.start)
        assertEquals(Instant.parse("2026-12-19T07:00:00Z"), planned.session.end)
        assertEquals(planned.session.end, d.wake)
    }

    @Test fun `today before a night could have ended is planned, not editable`() {
        val early = Instant.parse("2026-12-18T05:00:00Z")
        assertTrue(state(emptyList(), at = early).day(0).night is DayNight.Planned)
    }

    @Test fun `while asleep today is sleeping and the wake is the next seven am`() {
        val since = Instant.parse("2026-12-18T01:20:00Z")
        val d = state(emptyList(), at = Instant.parse("2026-12-18T03:00:00Z"), sleeping = since).day(0)
        assertEquals(DayNight.Sleeping(since), d.night)
        assertEquals(Instant.parse("2026-12-18T07:00:00Z"), d.wake)
    }

    @Test fun `debt counts the recorded nights`() {
        val shorts = (1L..4L).map { k ->
            night("n$k", "2026-12-${18 - k}T01:00:00Z", "2026-12-${18 - k}T06:00:00Z")
        }
        assertTrue(state(shorts).debt > Duration.ZERO)
    }
}
