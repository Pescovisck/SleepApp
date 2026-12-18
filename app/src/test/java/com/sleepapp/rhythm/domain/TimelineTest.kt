package com.sleepapp.rhythm.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

class TimelineTest {
    private val zone = ZoneId.of("Europe/Berlin")
    private fun at(y: Int, mo: Int, d: Int, h: Int, mi: Int, s: Int = 0): Instant =
        LocalDateTime.of(y, mo, d, h, mi, s).atZone(zone).toInstant()
    private fun night(start: Instant, end: Instant, source: SleepSession.Source = SleepSession.Source.AUTO) =
        SleepSession("n", start, end, source)

    @Test fun `snap rounds down below the midpoint`() =
        assertEquals(at(2026, 12, 17, 22, 0), snapToQuarter(at(2026, 12, 17, 22, 7)))

    @Test fun `snap rounds up from the midpoint`() =
        assertEquals(at(2026, 12, 17, 22, 15), snapToQuarter(at(2026, 12, 17, 22, 8)))

    @Test fun `snap handles seconds`() =
        assertEquals(at(2026, 12, 17, 22, 30), snapToQuarter(at(2026, 12, 17, 22, 22, 30)))

    @Test fun `axis starts at 18-00 the day before the night's middle and is 36 hours long`() {
        val axis = timelineAxis(at(2026, 12, 17, 3, 0), zone)
        assertEquals(at(2026, 12, 16, 18, 0), axis.start)
        assertEquals(Duration.ofHours(36), Duration.between(axis.start, axis.end))
        assertEquals(310L, axis.minutesFromStart(at(2026, 12, 16, 23, 10)))
        assertEquals(at(2026, 12, 16, 23, 10), axis.instantAt(310))
    }

    @Test fun `axis stays put while the night is dragged within the same night`() =
        assertEquals(timelineAxis(at(2026, 12, 17, 2, 0), zone), timelineAxis(at(2026, 12, 17, 5, 0), zone))

    @Test fun `axis is 36 real hours across the autumn clock change`() {
        val axis = timelineAxis(at(2026, 10, 25, 1, 0), zone)
        assertEquals(at(2026, 10, 24, 18, 0), axis.start)
        assertEquals(Duration.ofHours(36), Duration.between(axis.start, axis.end))
    }

    private val now = at(2026, 12, 17, 10, 0)

    @Test fun `no placeholder when a night ended recently`() =
        assertFalse(needsPlaceholder(listOf(night(now.minus(Duration.ofHours(17)), now.minus(Duration.ofHours(10)))), null, now))

    @Test fun `placeholder when the latest night ended over 36 hours ago`() =
        assertTrue(needsPlaceholder(listOf(night(now.minus(Duration.ofHours(48)), now.minus(Duration.ofHours(40)))), null, now))

    @Test fun `no placeholder while asleep`() =
        assertFalse(needsPlaceholder(emptyList(), now.minus(Duration.ofHours(2)), now))

    @Test fun `placeholder for an empty history`() = assertTrue(needsPlaceholder(emptyList(), null, now))

    @Test fun `placeholder starts at last night's bedtime and lasts 7 hours`() {
        val p = placeholderNight(now, LocalTime.of(23, 0), zone)
        assertEquals(at(2026, 12, 16, 23, 0), p.start)
        assertEquals(Duration.ofHours(7), p.duration)
        assertEquals(SleepSession.Source.MANUAL, p.source)
    }

    @Test fun `placeholder never ends in the future`() {
        val p = placeholderNight(at(2026, 12, 17, 5, 0), LocalTime.of(23, 0), zone)
        assertEquals(at(2026, 12, 15, 23, 0), p.start)
    }

    private val recorded = night(at(2026, 12, 16, 23, 0), at(2026, 12, 17, 7, 0))

    @Test fun `moveStart snaps and keeps the id`() {
        val moved = moveStart(recorded, at(2026, 12, 16, 22, 52))
        assertEquals(at(2026, 12, 16, 22, 45), moved.start)
        assertEquals("n", moved.id)
        assertEquals(SleepSession.Source.EDITED, moved.source)
    }

    @Test fun `moveStart cannot leave under 90 minutes`() =
        assertEquals(at(2026, 12, 17, 5, 30), moveStart(recorded, at(2026, 12, 17, 6, 50)).start)

    @Test fun `moveStart cannot exceed 16 hours`() =
        assertEquals(at(2026, 12, 16, 15, 0), moveStart(recorded, at(2026, 12, 16, 9, 0)).start)

    @Test fun `manual sessions stay manual`() {
        val m = night(at(2026, 12, 16, 23, 0), at(2026, 12, 17, 6, 0), SleepSession.Source.MANUAL)
        assertEquals(SleepSession.Source.MANUAL, moveEnd(m, at(2026, 12, 17, 6, 30), now).source)
    }

    @Test fun `moveEnd cannot pass now`() =
        assertEquals(now, moveEnd(recorded, at(2026, 12, 17, 12, 0), now).end)

    @Test fun `moveEnd cannot leave under 90 minutes`() =
        assertEquals(at(2026, 12, 17, 0, 30), moveEnd(recorded, at(2026, 12, 16, 23, 10), now).end)

    @Test fun `moveEnd cannot exceed 16 hours`() {
        val late = night(at(2026, 12, 16, 12, 0), at(2026, 12, 16, 20, 0))
        assertEquals(at(2026, 12, 17, 4, 0), moveEnd(late, at(2026, 12, 17, 9, 45), now).end)
    }
}
