package com.sleepapp.rhythm.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.util.Locale

class DayLabelTest {
    private val today = LocalDate.of(2026, 12, 18)

    @Test fun `today tomorrow and yesterday are named`() {
        assertEquals("Today", dayLabel(today, today, Locale.ENGLISH))
        assertEquals("Tomorrow", dayLabel(today.plusDays(1), today, Locale.ENGLISH))
        assertEquals("Yesterday", dayLabel(today.minusDays(1), today, Locale.ENGLISH))
    }

    @Test fun `other days show weekday and date`() {
        assertEquals("Sun 20 Dec", dayLabel(today.plusDays(2), today, Locale.ENGLISH))
        assertEquals("Tue 15 Dec", dayLabel(today.minusDays(3), today, Locale.ENGLISH))
    }
}
