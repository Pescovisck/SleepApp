package com.sleepapp.rhythm.domain

import com.sleepapp.rhythm.domain.SleepSession.Source.AUTO
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

class SleepDebtTest {
    private val utc = ZoneOffset.UTC
    private val today = LocalDate.of(2026, 12, 17)
    private val need = Duration.ofHours(8)

    /** A session of [hours] ending at 07:00 UTC on [wakeDate]. */
    private fun night(id: String, wakeDate: LocalDate, hours: Long): SleepSession {
        val end = wakeDate.atTime(7, 0).toInstant(utc)
        return SleepSession(id, end.minus(Duration.ofHours(hours)), end, AUTO)
    }

    @Test
    fun emptyHistoryIsZero() {
        assertEquals(Duration.ZERO, sleepDebt(emptyList(), need, today, utc))
    }

    @Test
    fun shortNightsAddUp() {
        val s = listOf(night("a", today, 6), night("b", today.minusDays(1), 7))
        assertEquals(Duration.ofHours(3), sleepDebt(s, need, today, utc))
    }

    @Test
    fun longNightDoesNotCreateCredit() {
        val s = listOf(night("a", today, 10), night("b", today.minusDays(1), 7))
        assertEquals(Duration.ofHours(1), sleepDebt(s, need, today, utc))
    }

    @Test
    fun olderThanFourteenDaysIgnored() {
        assertEquals(Duration.ZERO, sleepDebt(listOf(night("a", today.minusDays(14), 4)), need, today, utc))
        assertEquals(Duration.ofHours(4), sleepDebt(listOf(night("a", today.minusDays(13), 4)), need, today, utc))
    }

    @Test
    fun splitNightSumsByWakeDate() {
        val end1 = today.atTime(3, 0).toInstant(utc)
        val end2 = today.atTime(7, 0).toInstant(utc)
        val s = listOf(
            SleepSession("a", end1.minus(Duration.ofHours(3)), end1, AUTO),
            SleepSession("b", end2.minus(Duration.ofHours(3)), end2, AUTO),
        )
        assertEquals(Duration.ofHours(2), sleepDebt(s, need, today, utc))
    }

    @Test
    fun dstNightUsesRealDuration() {
        val lisbon = ZoneId.of("Europe/Lisbon")
        val start = Instant.parse("2026-10-24T22:00:00Z") // 23:00 local (WEST)
        val end = Instant.parse("2026-10-25T07:00:00Z")   // 07:00 local (WET), a 9h real night
        val s = listOf(SleepSession("a", start, end, AUTO))
        assertEquals(Duration.ofHours(1), sleepDebt(s, Duration.ofHours(10), LocalDate.of(2026, 10, 25), lisbon))
    }
}
