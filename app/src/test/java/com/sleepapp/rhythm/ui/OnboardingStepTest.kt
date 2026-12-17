package com.sleepapp.rhythm.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OnboardingStepTest {
    @Test
    fun stepsRunInTheOrderTheUserSeesThem() {
        assertEquals(
            listOf("BEDTIME", "NEED", "HEALTH", "SUMMARY", "FINISH"),
            OnboardingStep.entries.map { it.name },
        )
    }

    @Test
    fun nextAndPreviousStopAtTheEnds() {
        assertNull(OnboardingStep.BEDTIME.previous())
        assertNull(OnboardingStep.FINISH.next())
        assertEquals(OnboardingStep.NEED, OnboardingStep.BEDTIME.next())
        assertEquals(OnboardingStep.SUMMARY, OnboardingStep.FINISH.previous())
    }
}
