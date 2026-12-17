package com.sleepapp.rhythm.ui

import com.sleepapp.rhythm.domain.SleepSession
import com.sleepapp.rhythm.domain.SleepSession.Source
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneOffset

class SessionEditsTest {
    private val utc = ZoneOffset.UTC
    private val original = SleepSession(
        "a", Instant.parse("2026-12-16T23:20:00Z"), Instant.parse("2026-12-17T06:32:00Z"), Source.AUTO,
    )

    @Test
    fun editMarksSessionEdited() {
        val e = adjustTimes(original, LocalTime.of(23, 0), LocalTime.of(6, 30), utc)!!
        assertEquals(Source.EDITED, e.source)
        assertEquals("a", e.id)
        assertEquals(Instant.parse("2026-12-16T23:00:00Z"), e.start)
        assertEquals(Instant.parse("2026-12-17T06:30:00Z"), e.end)
    }

    @Test
    fun overnightSessionKeepsStartOnPreviousDay() {
        val e = adjustTimes(original, LocalTime.of(22, 45), LocalTime.of(6, 32), utc)!!
        assertEquals(Instant.parse("2026-12-16T22:45:00Z"), e.start)
    }

    @Test
    fun couldntSleepMovesStartLaterSameNight() {
        val e = adjustTimes(original, LocalTime.of(1, 0), LocalTime.of(6, 32), utc)!!
        assertEquals(Instant.parse("2026-12-17T01:00:00Z"), e.start)
        assertEquals(Duration.ofMinutes(332), e.duration)
    }

    @Test
    fun overSixteenHoursIsRejected() {
        assertNull(adjustTimes(original, LocalTime.of(6, 33), LocalTime.of(6, 32), utc))
    }
}
