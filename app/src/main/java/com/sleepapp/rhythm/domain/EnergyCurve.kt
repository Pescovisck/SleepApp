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
private const val CYCLE_MINUTES = 1440
private const val CURVE_STEP_MINUTES = 10
private const val STEP_MINUTES = 15
private const val MID_LEVEL = 55.0
private const val MAX_DEBT_DAMPING = 0.4
private const val DEBT_FULL_DAMPING_MINUTES = 600.0

private const val PEAK_MIN = 210L
private const val DIP_MIN = 480L
private const val SECOND_WIND_MIN = 660L

/** Minutes since wake -> level at zero debt. An approximation of a generic circadian day. */
private val anchors = listOf(0 to 35.0, 210 to 90.0, 480 to 55.0, 660 to 75.0, 900 to 20.0, CYCLE_MINUTES to 35.0)

/** The rhythm repeats every 24 hours in both directions, so the line never has to end. */
private fun baseLevel(minutesSinceWake: Double): Double {
    val minutes = ((minutesSinceWake % CYCLE_MINUTES) + CYCLE_MINUTES) % CYCLE_MINUTES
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

/** The curve for any stretch of time, every 10 minutes, reaching at least a little past both ends. */
fun energyCurve(wake: Instant, debt: Duration, from: Instant, to: Instant): List<EnergyPoint> {
    val first = Math.floorDiv(Duration.between(wake, from).toMinutes(), CURVE_STEP_MINUTES.toLong()).toInt() * CURVE_STEP_MINUTES
    val last = (Math.floorDiv(Duration.between(wake, to).toMinutes(), CURVE_STEP_MINUTES.toLong()).toInt() + 1) * CURVE_STEP_MINUTES
    return (first..last step CURVE_STEP_MINUTES).map { EnergyPoint(it, scaled(baseLevel(it.toDouble()), debt)) }
}

fun energyMarkers(wake: Instant, debt: Duration): EnergyMarkers = EnergyMarkers(
    peak = wake.plus(Duration.ofMinutes(PEAK_MIN)),
    dip = wake.plus(Duration.ofMinutes(DIP_MIN)),
    secondWind = wake.plus(Duration.ofMinutes(SECOND_WIND_MIN)),
)

fun defaultWake(today: LocalDate, zone: ZoneId): Instant =
    today.atTime(LocalTime.of(7, 0)).atZone(zone).toInstant()
