package com.sleepapp.rhythm.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant

class SleepDetectorTest {
    private val t0 = Instant.parse("2026-12-16T23:00:00Z")
    private fun at(min: Long) = t0.plus(Duration.ofMinutes(min))
    private var ids = 0
    private fun detector(state: DetectorState = DetectorState.AWAKE) =
        SleepDetector(DetectorConfig(), { "id${ids++}" }, state)

    private fun SleepDetector.feed(
        fromMin: Long,
        toMin: Long,
        screenOn: Boolean = false,
        moving: Boolean = false,
        dark: Boolean = true,
        charging: Boolean = false,
    ): List<DetectorEvent> = (fromMin..toMin).mapNotNull {
        onSignals(Signals(at(it), screenOn, moving, dark, charging))
    }

    private fun List<DetectorEvent>.ended() = filterIsInstance<DetectorEvent.Ended>().map { it.session }

    @Test
    fun startsAfterTwentyQuietMinutesAndBackdates() {
        val d = detector()
        val events = d.feed(0, 420) + d.feed(421, 423, screenOn = true)
        assertEquals(DetectorEvent.Started(at(20)), events.first())
        val s = events.ended().single()
        assertEquals(at(0), s.start)
        assertEquals(at(421), s.end)
        assertEquals(SleepSession.Source.AUTO, s.source)
    }

    @Test
    fun chargingShortensStart() {
        val d = detector()
        assertEquals(DetectorEvent.Started(at(10)), d.feed(0, 12, charging = true).first())
    }

    @Test
    fun noStartBeforeQuietThreshold() {
        assertTrue(detector().feed(0, 18).isEmpty())
    }

    @Test
    fun bathroomTripDoesNotEndSession() {
        val d = detector()
        val events = d.feed(0, 180) + d.feed(181, 181, screenOn = true) + d.feed(182, 400) +
            d.feed(401, 403, screenOn = true)
        val s = events.ended().single()
        assertEquals(at(0), s.start)
        assertEquals(at(401), s.end)
    }

    @Test
    fun carriedPhoneEndsAtMovementStart() {
        val d = detector()
        val s = (d.feed(0, 300) + d.feed(301, 306, moving = true)).ended().single()
        assertEquals(at(301), s.end)
    }

    @Test
    fun daylightEndsAtLightStart() {
        val d = detector()
        val s = (d.feed(0, 300) + d.feed(301, 331, dark = false)).ended().single()
        assertEquals(at(301), s.end)
    }

    @Test
    fun signalGapEndsAtLastSignal() {
        val d = detector()
        val s = (d.feed(0, 240) + d.feed(600, 600, screenOn = true)).ended().single()
        assertEquals(at(0), s.start)
        assertEquals(at(240), s.end)
    }

    @Test
    fun maxSessionCapsAtTwelveHours() {
        val d = detector()
        val s = d.feed(0, 800).ended().first()
        assertEquals(Duration.ofHours(12), s.duration)
    }

    @Test
    fun shortSessionDiscarded() {
        val d = detector()
        val events = d.feed(0, 60) + d.feed(61, 63, screenOn = true)
        assertTrue(events.ended().isEmpty())
        assertEquals(DetectorEvent.Discarded(at(0), at(61)), events.last())
    }

    @Test
    fun windowClosedClearsQuietStretchWhenAwake() {
        val d = detector()
        d.feed(0, 15)
        assertNull(d.onWindowClosed(at(16)))
        // Without the reset, the quiet stretch from minute 0 would start a session at minute 20.
        assertTrue(d.feed(17, 25).isEmpty())
    }

    @Test
    fun windowClosedEndsSleepingSession() {
        val d = detector()
        d.feed(0, 300)
        val s = (d.onWindowClosed(at(301)) as DetectorEvent.Ended).session
        assertEquals(at(301), s.end)
    }

    @Test
    fun snapshotRestoreContinuesSession() {
        val first = detector()
        first.feed(0, 120)
        val restored = detector(DetectorState.decode(first.snapshot().encode()))
        val s = (restored.feed(121, 300) + restored.feed(301, 303, screenOn = true)).ended().single()
        assertEquals(at(0), s.start)
        assertEquals(at(301), s.end)
    }

    @Test
    fun forceStartAndEndKeepShortManualSession() {
        val d = detector()
        assertEquals(DetectorEvent.Started(at(0)), d.forceStart(at(0)))
        val s = (d.forceEnd(at(30)) as DetectorEvent.Ended).session
        assertEquals(Duration.ofMinutes(30), s.duration)
        assertEquals(SleepSession.Source.MANUAL, s.source)
    }

    @Test
    fun forceEndWhenAwakeDoesNothing() {
        assertNull(detector().forceEnd(at(5)))
        assertNotNull(detector().forceStart(at(5)))
    }
}
