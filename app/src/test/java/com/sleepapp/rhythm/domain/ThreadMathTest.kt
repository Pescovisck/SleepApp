package com.sleepapp.rhythm.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

class ThreadMathTest {
    private val utc = ZoneOffset.UTC
    private val berlin = ZoneId.of("Europe/Berlin")
    private val start = Instant.parse("2026-12-11T00:00:00Z")

    @Test fun `y grows 28 dp per real hour`() {
        assertEquals(0.0, threadY(start, start), 1e-9)
        assertEquals(28.0, threadY(start, start.plusSeconds(3600)), 1e-9)
    }

    @Test fun `y and instant convert back and forth`() {
        val t = start.plusMillis(123_456_789)
        assertEquals(t, threadInstant(start, threadY(start, t)))
    }

    @Test fun `a 25 hour autumn day is 700 dp tall`() {
        val from = LocalDateTime.of(2026, 10, 25, 0, 0).atZone(berlin).toInstant()
        val to = LocalDateTime.of(2026, 10, 26, 0, 0).atZone(berlin).toInstant()
        assertEquals(700.0, threadY(from, to), 1e-9)
    }

    @Test fun `the thread is 5 dp thin at no energy and 22 dp fat at full energy`() {
        assertEquals(5.0, threadHalfWidth(0), 1e-9)
        assertEquals(22.0, threadHalfWidth(100), 1e-9)
    }

    private val today = LocalDate.of(2026, 12, 18) // window starts on day -7 = 2026-12-11

    @Test fun `scrolled to the top the focus day is seven days back`() =
        assertEquals(-7, threadFocusOffset(start, 0.0, 600.0, today, utc))

    @Test fun `the day under the upper third of the screen is the focus day`() {
        // 7 days later is today's midnight: y = 7 * 24 * 28 = 4704; put the upper third at 12:00 today
        val scroll = 4704.0 + 12 * 28.0 - 600.0 / 3
        assertEquals(0, threadFocusOffset(start, scroll, 600.0, today, utc))
    }

    @Test fun `the focus day clamps at both ends`() {
        assertEquals(-7, threadFocusOffset(start, -500.0, 600.0, today, utc))
        assertEquals(2, threadFocusOffset(start, 1_000_000.0, 600.0, today, utc))
    }

    @Test fun `hour marks are every three local hours`() {
        val marks = threadHourMarks(Instant.parse("2026-12-18T00:00:00Z"), Instant.parse("2026-12-19T00:00:00Z"), utc)
        assertEquals((0..21 step 3).map { Instant.parse("2026-12-18T%02d:00:00Z".format(it)) }, marks)
    }

    @Test fun `hour marks follow the local clock across a clock change`() {
        val from = LocalDateTime.of(2026, 10, 25, 0, 0).atZone(berlin).toInstant()
        val to = LocalDateTime.of(2026, 10, 26, 0, 0).atZone(berlin).toInstant()
        val marks = threadHourMarks(from, to, berlin)
        assertEquals(8, marks.size)
        assertTrue(marks.all { it.atZone(berlin).hour % 3 == 0 && it.atZone(berlin).minute == 0 })
    }
}
