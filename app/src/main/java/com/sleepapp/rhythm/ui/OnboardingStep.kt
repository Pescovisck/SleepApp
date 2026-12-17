package com.sleepapp.rhythm.ui

enum class OnboardingStep {
    BEDTIME, NEED, HEALTH, SUMMARY, FINISH;

    fun next(): OnboardingStep? = entries.getOrNull(ordinal + 1)
    fun previous(): OnboardingStep? = entries.getOrNull(ordinal - 1)
}
