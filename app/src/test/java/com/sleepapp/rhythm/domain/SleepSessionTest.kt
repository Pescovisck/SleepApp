package com.sleepapp.rhythm.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Duration
import java.time.Instant

class SleepSessionTest {
    private val t0 = Instant.parse("2026-12-16T23:00:00Z")

    @Test
    fun durationIsEndMinusStart() {
        val s = SleepSession("a", t0, t0.plus(Duration.ofMinutes(450)), SleepSession.Source.AUTO)
        assertEquals(Duration.ofMinutes(450), s.duration)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsEndNotAfterStart() {
        SleepSession("a", t0, t0, SleepSession.Source.AUTO)
    }
}
