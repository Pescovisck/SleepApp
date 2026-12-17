package com.sleepapp.rhythm.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class EnergyCurveTest {
    private val wake = Instant.parse("2026-12-17T07:00:00Z")
    private fun at(min: Long) = wake.plus(Duration.ofMinutes(min))

    @Test
    fun zeroDebtPeakIsNinety() {
        assertEquals(90, energyAt(wake, at(210), Duration.ZERO))
    }

    @Test
    fun dipAtEightHours() {
        assertEquals(55, energyAt(wake, at(480), Duration.ZERO))
    }

    @Test
    fun debtShrinksSwing() {
        val peak = energyAt(wake, at(210), Duration.ofHours(3))
        assertTrue(peak < 90 && peak > 55)
        assertEquals(76, energyAt(wake, at(210), Duration.ofHours(20)))
    }

    @Test
    fun markersAreAnchorOffsets() {
        val m = energyMarkers(wake, Duration.ZERO)
        assertEquals(at(210), m.peak)
        assertEquals(at(480), m.dip)
        assertEquals(at(660), m.secondWind)
    }

    @Test
    fun defaultWakeIsSevenAm() {
        assertEquals(
            Instant.parse("2026-12-17T07:00:00Z"),
            defaultWake(LocalDate.of(2026, 12, 17), ZoneOffset.UTC),
        )
    }

    @Test
    fun dayCoversSixteenHoursEveryFifteenMinutes() {
        val d = energyDay(wake, Duration.ZERO)
        assertEquals(0, d.first().minutesSinceWake)
        assertEquals(960, d.last().minutesSinceWake)
        assertEquals(65, d.size)
    }

    @Test
    fun levelAlwaysInRange() {
        for (debt in listOf(Duration.ZERO, Duration.ofHours(3), Duration.ofHours(30))) {
            energyDay(wake, debt).forEach { assertTrue(it.level in 0..100) }
        }
    }
}
