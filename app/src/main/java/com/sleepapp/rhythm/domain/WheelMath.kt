package com.sleepapp.rhythm.domain

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt

const val WHEEL_DAYS_BACK = 7
const val WHEEL_DAYS_AHEAD = 2

private const val TWO_PI = 2 * PI
private const val DEPTH_STRENGTH = 0.85
private const val FLING_SECONDS = 0.2

/** Midnight is at the top and time runs clockwise. */
fun hourToAngle(hours: Double): Double = hours / 24.0 * TWO_PI - PI / 2

/** The hour of day (0 until 24) at an angle. */
fun angleToHour(angle: Double): Double {
    val turns = (angle + PI / 2) / TWO_PI
    return (turns - floor(turns)) * 24.0
}

/** How far a finger moved round the wheel, in days: one full turn is 1.0, clockwise is positive, shortest way round. */
fun angleDeltaDays(previous: Double, current: Double): Double {
    var d = current - previous
    while (d > PI) d -= TWO_PI
    while (d < -PI) d += TWO_PI
    return d / TWO_PI
}

fun clampCamera(cam: Double): Double = cam.coerceIn(-WHEEL_DAYS_BACK.toDouble(), WHEEL_DAYS_AHEAD.toDouble())

/** The day offset to glide to after letting go: the nearest day, carried a little by the fling. */
fun settleTarget(cam: Double, velocityDaysPerSecond: Double): Int =
    clampCamera(cam + velocityDaysPerSecond * FLING_SECONDS).roundToInt()

/** Ring radius at [depth] days ahead of the camera. With [open] = 0 every ring has the same radius, so rest is a true circle. */
fun tunnelRadius(depth: Double, open: Double, radius: Double): Double =
    radius / (1.0 + DEPTH_STRENGTH * open * depth)

/** Only the front ring shows at rest; other turns appear as the tunnel opens and fade with distance. */
fun tunnelOpacity(depth: Double, open: Double, front: Boolean): Double =
    if (front) 1.0 else open * max(0.15, 1.0 - max(0.0, depth) * 0.27)

/**
 * The moment a handle on [date]'s wheel points at. A bedtime handle in the evening (after noon) is the evening
 * before [date]; every other handle is on [date] itself.
 */
fun wheelHourToInstant(date: LocalDate, hour: Double, isBedtime: Boolean, zone: ZoneId): Instant {
    val day = if (isBedtime && hour > 12.0) date.minusDays(1) else date
    return day.atStartOfDay(zone).toInstant().plusSeconds((hour * 3600).toLong())
}
