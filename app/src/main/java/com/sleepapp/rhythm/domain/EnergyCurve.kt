package com.sleepapp.rhythm.domain

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt

data class EnergyPoint(val minutesSinceWake: Int, val level: Int)
data class EnergyMarkers(val peak: Instant, val dip: Instant, val secondWind: Instant)

private const val DAY_MINUTES = 960
private const val STEP_MINUTES = 15
private const val MID_LEVEL = 55.0
private const val MAX_DEBT_DAMPING = 0.4
private const val DEBT_FULL_DAMPING_MINUTES = 600.0

private const val PEAK_MIN = 210L
private const val DIP_MIN = 480L
private const val SECOND_WIND_MIN = 660L

/** Minutes since wake -> level at zero debt. An approximation of a generic circadian day. */
private val anchors = listOf(0 to 35.0, 210 to 90.0, 480 to 55.0, 660 to 75.0, 900 to 20.0)

private fun baseLevel(minutes: Double): Double {
    if (minutes <= anchors.first().first) return anchors.first().second
    if (minutes >= anchors.last().first) return anchors.last().second
    val i = anchors.indexOfLast { it.first <= minutes }
    val (m0, v0) = anchors[i]
    val (m1, v1) = anchors[i + 1]
    val f = (minutes - m0) / (m1 - m0)
    return v0 + (v1 - v0) * (1 - cos(PI * f)) / 2
}

private fun scaled(base: Double, debt: Duration): Int {
    val damping = min(debt.toMinutes() / DEBT_FULL_DAMPING_MINUTES, MAX_DEBT_DAMPING)
    val m = 1 - damping
    return (MID_LEVEL + (base - MID_LEVEL) * m).roundToInt().coerceIn(0, 100)
}

fun energyAt(wake: Instant, now: Instant, debt: Duration): Int {
    val minutes = Duration.between(wake, now).seconds / 60.0
    return scaled(baseLevel(minutes), debt)
}

fun energyDay(wake: Instant, debt: Duration): List<EnergyPoint> =
    (0..DAY_MINUTES step STEP_MINUTES).map { EnergyPoint(it, scaled(baseLevel(it.toDouble()), debt)) }

fun energyMarkers(wake: Instant, debt: Duration): EnergyMarkers = EnergyMarkers(
    peak = wake.plus(Duration.ofMinutes(PEAK_MIN)),
    dip = wake.plus(Duration.ofMinutes(DIP_MIN)),
    secondWind = wake.plus(Duration.ofMinutes(SECOND_WIND_MIN)),
)

fun defaultWake(today: LocalDate, zone: ZoneId): Instant =
    today.atTime(LocalTime.of(7, 0)).atZone(zone).toInstant()
