package com.sleepapp.rhythm.domain

import com.sleepapp.rhythm.domain.SleepSession.Source
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

class NightWindowTest {
    private val utc = ZoneOffset.UTC

    private fun nightStarting(day: Int, hour: Int, minute: Int, source: Source = Source.AUTO): SleepSession {
        val start = LocalDate.of(2026, 12, day).atTime(hour, minute).toInstant(utc)
        return SleepSession("n$day-$hour$minute", start, start.plus(Duration.ofHours(7)), source)
    }

    @Test
    fun windowAroundEveningBedtime() {
        val w = nightWindowFor(LocalTime.of(23, 0), LocalDate.of(2026, 12, 16), utc)
        assertEquals(Instant.parse("2026-12-16T21:00:00Z"), w.start)
        assertEquals(Instant.parse("2026-12-17T11:00:00Z"), w.end)
    }

    @Test
    fun bedtimeAfterMidnightWindow() {
        val w = nightWindowFor(LocalTime.of(0, 30), LocalDate.of(2026, 12, 16), utc)
        assertEquals(Instant.parse("2026-12-16T22:30:00Z"), w.start)
        assertEquals(Instant.parse("2026-12-17T12:30:00Z"), w.end)
    }

    @Test
    fun windowSurvivesSpringForward() {
        val lisbon = ZoneId.of("Europe/Lisbon") // clocks jump 01:00 -> 02:00 on 2026-03-29
        val w = nightWindowFor(LocalTime.of(0, 30), LocalDate.of(2026, 3, 28), lisbon)
        assertEquals(Instant.parse("2026-03-28T22:30:00Z"), w.start)
        assertEquals(Instant.parse("2026-03-29T12:30:00Z"), w.end) // 12h of real time later
    }

    @Test
    fun learnKeepsCurrentWithTwoNights() {
        val s = listOf(nightStarting(14, 1, 0), nightStarting(15, 1, 0))
        assertEquals(LocalTime.of(23, 0), learnBedtime(LocalTime.of(23, 0), s, utc))
    }

    @Test
    fun learnMovesAtMostThirtyMinutes() {
        val s = listOf(nightStarting(13, 1, 0), nightStarting(14, 1, 0), nightStarting(15, 1, 0))
        assertEquals(LocalTime.of(23, 30), learnBedtime(LocalTime.of(23, 0), s, utc))
    }

    @Test
    fun learnIsCircularAcrossMidnight() {
        val s = listOf(nightStarting(13, 23, 50), nightStarting(15, 0, 10), nightStarting(16, 0, 0))
        assertEquals(LocalTime.of(0, 0), learnBedtime(LocalTime.of(23, 45), s, utc))
    }

    @Test
    fun learnIgnoresManualSessions() {
        val s = listOf(
            nightStarting(13, 3, 0, Source.MANUAL),
            nightStarting(14, 3, 0, Source.MANUAL),
            nightStarting(15, 3, 0, Source.MANUAL),
        )
        assertEquals(LocalTime.of(23, 0), learnBedtime(LocalTime.of(23, 0), s, utc))
    }
}

class RelevantWindowTest {
    private val utc = ZoneOffset.UTC
    private val bedtime = LocalTime.of(0, 30) // after midnight: Review Focus 1

    @Test
    fun insideWindowReturnsThatWindow() {
        val w = relevantWindow(Instant.parse("2026-12-17T03:00:00Z"), bedtime, utc)
        assertEquals(Instant.parse("2026-12-16T22:30:00Z"), w.start)
        assertEquals(Instant.parse("2026-12-17T12:30:00Z"), w.end)
    }

    @Test
    fun outsideWindowReturnsNextWindow() {
        val w = relevantWindow(Instant.parse("2026-12-17T15:00:00Z"), bedtime, utc)
        assertEquals(Instant.parse("2026-12-17T22:30:00Z"), w.start)
    }

    @Test
    fun justBeforeWindowStartReturnsThatWindow() {
        val w = relevantWindow(Instant.parse("2026-12-17T22:29:00Z"), bedtime, utc)
        assertEquals(Instant.parse("2026-12-17T22:30:00Z"), w.start)
    }
}
