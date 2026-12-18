package com.sleepapp.rhythm.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sleepapp.rhythm.domain.WHEEL_DAYS_AHEAD
import com.sleepapp.rhythm.domain.WHEEL_DAYS_BACK
import com.sleepapp.rhythm.domain.energyAt
import com.sleepapp.rhythm.domain.hourToAngle
import com.sleepapp.rhythm.domain.tunnelOpacity
import com.sleepapp.rhythm.domain.tunnelRadius
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private const val STEP_HOURS = 0.1
private val WALL = Color(0xFF2A2B35)

/**
 * The days seen from inside a cylinder: one turn of the spiral per day, later days farther down the tunnel and
 * smaller. [cam] is the camera's position in days; [open] is how far the tunnel has opened (0 = a flat circle).
 */
internal fun DrawScope.drawTunnel(
    state: WheelState, zone: ZoneId, cam: Float, open: Float, radius: Float, measurer: TextMeasurer,
    sleepColor: Color, labelColor: Color, onSurface: Color,
) {
    val c = center
    val front = cam.roundToInt().coerceIn(-WHEEL_DAYS_BACK, WHEEL_DAYS_AHEAD)
    val first = max(-WHEEL_DAYS_BACK, floor(cam - 0.7f).toInt())
    val last = min(WHEEL_DAYS_AHEAD, ceil(cam + 4f).toInt())
    val o = open.toDouble()

    // the wall: a ring at every midnight
    for (k in first..last + 1) {
        val depth = k - cam.toDouble()
        if (depth < -0.8) continue
        drawCircle(WALL, tunnelRadius(depth, o, radius.toDouble()).toFloat(), c, style = Stroke(1.dp.toPx()), alpha = (o * max(0.15, 1 - depth * 0.22)).toFloat().coerceIn(0f, 1f))
    }
    // the spiral on the wall
    for (k in first..last) {
        val day = state.day(k)
        val dayStart = day.date.atStartOfDay(zone).toInstant()
        val night = nightSession(day, state.now)
        val wakeH = hoursFrom(dayStart, night.end)
        val nextBedH = if (k + 1 <= WHEEL_DAYS_AHEAD) hoursFrom(dayStart, nightSession(state.day(k + 1), state.now).start)
        else hoursFrom(dayStart, day.date.atTime(state.usualBedtime).atZone(zone).toInstant())
        val faint = day.night is DayNight.Missing || day.night is DayNight.Planned
        var h = 0.0
        while (h < 24.0) {
            val d = k + h / 24.0
            val depth = d - cam
            if (depth > -0.9) {
                val r0 = tunnelRadius(depth, o, radius.toDouble())
                val r1 = tunnelRadius(depth + STEP_HOURS / 24.0, o, radius.toDouble())
                val a0 = hourToAngle(h)
                val a1 = hourToAngle(h + STEP_HOURS * 1.15)
                val asleep = h < wakeH || h >= nextBedH
                val level = energyAt(day.wake, dayStart.plusMillis(((h + STEP_HOURS / 2) * 3_600_000).toLong()), state.debt)
                val widthDp = if (asleep) 9.0 else 2.0 + level * 0.075
                val alpha = tunnelOpacity(depth, o, k == front) * (if (asleep && faint) 0.45 else 1.0)
                if (alpha > 0.02) {
                    drawLine(
                        if (asleep) sleepColor else energyColor(level),
                        Offset(c.x + (r0 * cos(a0)).toFloat(), c.y + (r0 * sin(a0)).toFloat()),
                        Offset(c.x + (r1 * cos(a1)).toFloat(), c.y + (r1 * sin(a1)).toFloat()),
                        strokeWidth = (widthDp * r0 / radius * density).toFloat().coerceAtLeast(1f),
                        cap = StrokeCap.Round, alpha = alpha.toFloat().coerceIn(0f, 1f),
                    )
                }
            }
            h += STEP_HOURS
        }
    }
    // today's now dot
    val nowH = hoursFrom(state.day(0).date.atStartOfDay(zone).toInstant(), state.now)
    val nowDepth = nowH / 24.0 - cam
    if (nowDepth > -0.5) {
        val r = tunnelRadius(nowDepth, o, radius.toDouble())
        val a = hourToAngle(nowH)
        drawCircle(NowCoral, (5.dp.toPx() * r / radius).toFloat().coerceAtLeast(2f), Offset(c.x + (r * cos(a)).toFloat(), c.y + (r * sin(a)).toFloat()), alpha = (open * tunnelOpacity(nowDepth, o, nowDepth in 0.0..1.0)).toFloat().coerceIn(0f, 1f))
    }
    // dates on the 12 o'clock ray
    for (k in first..last + 1) {
        if (k > WHEEL_DAYS_AHEAD) continue
        val depth = k - cam.toDouble()
        if (depth < -0.4) continue
        val r = tunnelRadius(depth, o, radius.toDouble()).toFloat()
        val on = k == front
        val text = state.day(k).date.format(DateTimeFormatter.ofPattern("EEE d MMM"))
        val m = measurer.measure(
            text,
            TextStyle(fontSize = (11f * r / radius).coerceIn(7f, 13f).sp, color = if (on) onSurface else labelColor, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium),
        )
        drawText(m, topLeft = Offset(c.x + 4.dp.toPx(), c.y - r - m.size.height - 1.dp.toPx()), alpha = (o * max(0.35, 1 - depth * 0.2)).toFloat().coerceIn(0f, 1f))
    }
}
