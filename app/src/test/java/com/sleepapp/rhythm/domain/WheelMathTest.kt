package com.sleepapp.rhythm.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI

class WheelMathTest {
    private val eps = 1e-9

    @Test fun `midnight is at the top and six hours is on the right`() {
        assertEquals(-PI / 2, hourToAngle(0.0), eps)
        assertEquals(0.0, hourToAngle(6.0), eps)
        assertEquals(PI / 2, hourToAngle(12.0), eps)
    }

    @Test fun `angle and hour convert back and forth`() {
        listOf(0.0, 6.0, 13.5, 23.75).forEach { assertEquals(it, angleToHour(hourToAngle(it)), 1e-6) }
    }

    @Test fun `angle to hour wraps into 0 until 24`() {
        val h = angleToHour(hourToAngle(5.0) + 2 * PI)
        assertTrue(h >= 0.0 && h < 24.0)
        assertEquals(5.0, h, 1e-6)
    }

    @Test fun `crossing the pi seam does not jump a day`() {
        assertEquals(0.2 / (2 * PI), angleDeltaDays(PI - 0.1, -PI + 0.1), eps)
        assertEquals(-0.2 / (2 * PI), angleDeltaDays(-PI + 0.1, PI - 0.1), eps)
    }

    @Test fun `a full finger turn is one day`() = assertEquals(0.25, angleDeltaDays(0.0, PI / 2), eps)

    @Test fun `the camera stays inside the window`() {
        assertEquals(-7.0, clampCamera(-9.0), eps)
        assertEquals(2.0, clampCamera(5.0), eps)
        assertEquals(0.3, clampCamera(0.3), eps)
    }

    @Test fun `settling goes to the nearest day, carried by the fling`() {
        assertEquals(0, settleTarget(0.4, 0.0))
        assertEquals(1, settleTarget(0.4, 2.0))
        assertEquals(2, settleTarget(1.9, 5.0))
        assertEquals(-7, settleTarget(-6.8, -5.0))
    }

    @Test fun `at rest every ring is the same size`() = assertEquals(100.0, tunnelRadius(1.0, 0.0, 100.0), eps)

    @Test fun `later days are smaller while travelling`() {
        assertEquals(100.0 / 1.85, tunnelRadius(1.0, 1.0, 100.0), 1e-9)
        assertTrue(tunnelRadius(2.0, 1.0, 100.0) < tunnelRadius(1.0, 1.0, 100.0))
    }

    @Test fun `only the front ring shows at rest`() {
        assertEquals(0.0, tunnelOpacity(2.0, 0.0, false), eps)
        assertEquals(1.0, tunnelOpacity(0.0, 0.0, true), eps)
    }

    @Test fun `distant turns fade`() {
        val near = tunnelOpacity(1.0, 1.0, false)
        val far = tunnelOpacity(3.0, 1.0, false)
        assertTrue(far in 0.0..1.0 && far < near)
    }

    private val zone = java.time.ZoneOffset.UTC
    private val day = java.time.LocalDate.of(2026, 12, 18)

    @Test fun `a bedtime in the evening is the evening before the day`() =
        assertEquals(java.time.Instant.parse("2026-12-17T23:30:00Z"), wheelHourToInstant(day, 23.5, true, zone))

    @Test fun `a bedtime after midnight is on the day itself`() =
        assertEquals(java.time.Instant.parse("2026-12-18T01:00:00Z"), wheelHourToInstant(day, 1.0, true, zone))

    @Test fun `a wake time is on the day itself`() =
        assertEquals(java.time.Instant.parse("2026-12-18T06:15:00Z"), wheelHourToInstant(day, 6.25, false, zone))
}
