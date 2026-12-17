package com.sleepapp.rhythm.ui

import com.sleepapp.rhythm.domain.SleepSession
import com.sleepapp.rhythm.domain.SleepSession.Source.AUTO
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset

class MorningNotifierTest {
    @Test
    fun notificationTextFormatsDuration() {
        val s = SleepSession("a", Instant.parse("2026-12-16T23:20:00Z"), Instant.parse("2026-12-17T06:32:00Z"), AUTO)
        assertEquals("Slept 7h 12m, 23:20 to 06:32. Tap to fix.", morningNotificationText(s, ZoneOffset.UTC))
    }

    @Test
    fun formatsShortAndRoundDurations() {
        assertEquals("45m", formatDuration(Duration.ofMinutes(45)))
        assertEquals("8h 00m", formatDuration(Duration.ofHours(8)))
    }
}
