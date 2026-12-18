package com.sleepapp.rhythm.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sleepapp.rhythm.domain.SleepSession
import com.sleepapp.rhythm.domain.angleDeltaDays
import com.sleepapp.rhythm.domain.angleToHour
import com.sleepapp.rhythm.domain.energyAt
import com.sleepapp.rhythm.domain.hourToAngle
import com.sleepapp.rhythm.domain.moveEnd
import com.sleepapp.rhythm.domain.moveStart
import com.sleepapp.rhythm.domain.wheelHourToInstant
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private enum class WheelEdge { BED, WAKE }

private val LOW_ENERGY = Color(0xFF3B3F8F)

internal fun energyColor(level: Int): Color = lerp(LOW_ENERGY, EnergyAmber, ((level - 20) / 75f).coerceIn(0f, 1f))

internal fun hoursFrom(dayStart: Instant, t: Instant): Double = Duration.between(dayStart, t).toMillis() / 3_600_000.0

/**
 * One day as a circle: midnight at the top, clockwise. The ring's thickness and colour are the energy; the
 * sleep arc has a handle on each end that can be dragged round the ring.
 */
@Composable
fun WheelRing(
    state: WheelState,
    day: WheelDay,
    session: SleepSession,
    base: SleepSession,
    zone: ZoneId,
    editable: Boolean,
    sleeping: Boolean,
    onPreview: (SleepSession?) -> Unit,
    onCommit: () -> Unit,
    onTapNight: () -> Unit,
    cam: Float,
    open: Float,
    onTravelStart: () -> Unit,
    onTravel: (Double) -> Unit,
    onTravelEnd: (Double) -> Unit,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer()
    val scheme = MaterialTheme.colorScheme
    val sleepColor = SleepIndigo
    val trackColor = scheme.surfaceContainerHigh
    val background = scheme.background
    val labelColor = scheme.onSurfaceVariant
    val tickColor = scheme.outlineVariant
    val onSurface = scheme.onSurface
    val handleFill = SleepIndigoDeep
    val handleOn = Color.White
    var dragging by remember { mutableStateOf<WheelEdge?>(null) }

    val latestSession by rememberUpdatedState(session)
    val latestBase by rememberUpdatedState(base)
    val latestDay by rememberUpdatedState(day)
    val latestNow by rememberUpdatedState(state.now)
    val latestCommit by rememberUpdatedState(onCommit)
    val latestPreview by rememberUpdatedState(onPreview)
    val latestTap by rememberUpdatedState(onTapNight)
    val latestEditable by rememberUpdatedState(editable)
    val latestSleeping by rememberUpdatedState(sleeping)
    val latestOpen by rememberUpdatedState(open)
    val latestTravelStart by rememberUpdatedState(onTravelStart)
    val latestTravel by rememberUpdatedState(onTravel)
    val latestTravelEnd by rememberUpdatedState(onTravelEnd)
    val dayFont = robotoFlex()

    Box(
        modifier.pointerInput(zone) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val c = Offset(size.width / 2f, size.height / 2f)
                val radius = min(size.width, size.height) * RING_FRACTION
                val grab = 28.dp.toPx()
                val s = latestSession
                val d = latestDay
                val dayStart = d.date.atStartOfDay(zone).toInstant()
                fun handle(h: Double): Offset {
                    val a = hourToAngle(h)
                    return Offset(c.x + radius * cos(a).toFloat(), c.y + radius * sin(a).toFloat())
                }
                val bedH = hoursFrom(dayStart, s.start)
                val wakeH = hoursFrom(dayStart, s.end)
                val edge = when {
                    !latestEditable || latestOpen > 0.05f -> null
                    !latestSleeping && (down.position - handle(bedH)).getDistance() <= grab -> WheelEdge.BED
                    (down.position - handle(wakeH)).getDistance() <= grab -> WheelEdge.WAKE
                    else -> null
                }
                if (edge != null) {
                    dragging = edge
                    try {
                        drag(down.id) { change ->
                            change.consume()
                            val angle = atan2((change.position.y - c.y).toDouble(), (change.position.x - c.x).toDouble())
                            val proposed = wheelHourToInstant(d.date, angleToHour(angle), edge == WheelEdge.BED, zone)
                            val moved = if (edge == WheelEdge.BED) moveStart(latestBase, proposed) else moveEnd(latestBase, proposed, latestNow)
                            latestPreview(moved)
                        }
                    } finally {
                        dragging = null
                    }
                    latestCommit()
                } else {
                    val slop = awaitTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
                    if (slop == null) {
                        // a tap: on the sleep arc it opens the exact-times dialog
                        val v = down.position - c
                        val dist = v.getDistance()
                        val tapHour = angleToHour(atan2(v.y.toDouble(), v.x.toDouble()))
                        val span = ((tapHour - bedH) % 24 + 24) % 24
                        if (latestEditable && latestOpen < 0.05f && dist in (radius - 24.dp.toPx())..(radius + 24.dp.toPx()) && span <= hoursFrom(s.start, s.end)) latestTap()
                    } else {
                        // turning the wheel: one finger revolution is one day
                        latestTravelStart()
                        var prev = atan2((down.position.y - c.y).toDouble(), (down.position.x - c.x).toDouble())
                        val samples = ArrayDeque<Pair<Long, Double>>()
                        var lastMove = down.uptimeMillis
                        fun step(change: androidx.compose.ui.input.pointer.PointerInputChange) {
                            val angle = atan2((change.position.y - c.y).toDouble(), (change.position.x - c.x).toDouble())
                            val delta = angleDeltaDays(prev, angle)
                            prev = angle
                            samples.addLast(change.uptimeMillis to delta)
                            while (samples.size > 1 && change.uptimeMillis - samples.first().first > 100) samples.removeFirst()
                            lastMove = change.uptimeMillis
                            latestTravel(delta)
                        }
                        step(slop)
                        drag(slop.id) { change -> change.consume(); step(change) }
                        val idle = android.os.SystemClock.uptimeMillis() - lastMove
                        val span = (samples.lastOrNull()?.first ?: 0L) - (samples.firstOrNull()?.first ?: 0L)
                        val velocity = if (idle > 80 || span < 20) 0.0 else samples.sumOf { it.second } / (span / 1000.0)
                        latestTravelEnd(velocity)
                    }
                }
            }
        },
    ) {
      Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - open }) {
        val c = center
        val radius = min(size.width, size.height) * RING_FRACTION
        val ringW = 22.dp.toPx()
        val dayStart = day.date.atStartOfDay(zone).toInstant()
        val topLeft = Offset(c.x - radius, c.y - radius)
        val arcSize = Size(radius * 2, radius * 2)

        drawCircle(trackColor, radius, c, style = Stroke(ringW))
        // energy along the ring: thicker and brighter when high
        for (i in 0 until 96) {
            val h0 = i * 0.25
            val level = energyAt(day.wake, dayStart.plusMillis(((h0 + 0.125) * 3_600_000).toLong()), state.debt)
            drawArc(
                energyColor(level), startAngle = Math.toDegrees(hourToAngle(h0)).toFloat(), sweepAngle = 3.75f + 0.5f,
                useCenter = false, topLeft = topLeft, size = arcSize,
                style = Stroke((3 + level * 0.1f).dp.toPx()),
            )
        }
        // hour ticks and labels
        for (h in 0 until 24) {
            val a = hourToAngle(h.toDouble())
            val r1 = radius + ringW / 2 + 5.dp.toPx()
            val r2 = r1 + (if (h % 6 == 0) 9.dp.toPx() else 5.dp.toPx())
            drawLine(
                tickColor, Offset(c.x + r1 * cos(a).toFloat(), c.y + r1 * sin(a).toFloat()),
                Offset(c.x + r2 * cos(a).toFloat(), c.y + r2 * sin(a).toFloat()), strokeWidth = if (h % 6 == 0) 2.dp.toPx() else 1.dp.toPx(),
            )
        }
        listOf(0, 6, 12, 18).forEach { h ->
            val a = hourToAngle(h.toDouble())
            val r = radius + ringW / 2 + 28.dp.toPx()
            val m = measurer.measure("%02d".format(h), TextStyle(fontSize = 11.sp, color = labelColor))
            drawText(m, topLeft = Offset(c.x + r * cos(a).toFloat() - m.size.width / 2f, c.y + r * sin(a).toFloat() - m.size.height / 2f))
        }
        drawSleepArc(session, day, dayStart, c, radius, ringW, topLeft, arcSize, sleepColor, background, dragging != null)
        // handles
        val bedH = hoursFrom(dayStart, session.start)
        val wakeH = hoursFrom(dayStart, session.end)
        if (editable) {
            if (!sleeping) drawHandle(c, radius, bedH, dragging == WheelEdge.BED, sleepColor, handleFill, handleOn)
            drawHandle(c, radius, wakeH, dragging == WheelEdge.WAKE, sleepColor, handleFill, handleOn)
        }
        // now
        if (day.date == state.now.atZone(zone).toLocalDate()) {
            val nowH = hoursFrom(dayStart, state.now)
            val a = hourToAngle(nowH)
            val p = Offset(c.x + radius * cos(a).toFloat(), c.y + radius * sin(a).toFloat())
            drawCircle(background, 9.dp.toPx(), p)
            drawCircle(NowCoral, 6.dp.toPx(), p)
        }
        // centre
        val date = day.date
        val weekday = measurer.measure(date.format(DateTimeFormatter.ofPattern("EEE")), TextStyle(fontSize = 30.sp, color = onSurface, fontFamily = dayFont, fontWeight = FontWeight.Medium))
        val dm = measurer.measure(date.format(DateTimeFormatter.ofPattern("d MMM")), TextStyle(fontSize = 13.sp, color = labelColor))
        drawText(weekday, topLeft = Offset(c.x - weekday.size.width / 2f, c.y - weekday.size.height / 2f - 8.dp.toPx()))
        drawText(dm, topLeft = Offset(c.x - dm.size.width / 2f, c.y + weekday.size.height / 2f - 10.dp.toPx()))
      }
      if (open > 0.01f) {
        Canvas(Modifier.fillMaxSize().clipToBounds().graphicsLayer { alpha = open }) {
            drawTunnel(state, zone, cam, open, min(size.width, size.height) * RING_FRACTION, measurer, sleepColor, labelColor, onSurface)
        }
      }
    }
}

internal const val RING_FRACTION = 0.30f

private fun DrawScope.drawSleepArc(
    s: SleepSession, day: WheelDay, dayStart: Instant, c: Offset, radius: Float, ringW: Float,
    topLeft: Offset, arcSize: Size, color: Color, background: Color, editing: Boolean,
) {
    val startDeg = Math.toDegrees(hourToAngle(hoursFrom(dayStart, s.start))).toFloat()
    val sweep = (hoursFrom(s.start, s.end) / 24.0 * 360.0).toFloat()
    val width = ringW * 0.74f
    when {
        editing -> {
            drawArc(color, startDeg, sweep, false, topLeft, arcSize, style = Stroke(width + 5.dp.toPx(), cap = StrokeCap.Round))
            drawArc(background, startDeg, sweep, false, topLeft, arcSize, style = Stroke(width - 2.dp.toPx(), cap = StrokeCap.Round), alpha = 0.72f)
        }
        day.night is DayNight.Missing ->
            drawArc(color, startDeg, sweep, false, topLeft, arcSize, style = Stroke(width * 0.6f, cap = StrokeCap.Butt, pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f, 14f))))
        day.night is DayNight.Planned ->
            drawArc(color, startDeg, sweep, false, topLeft, arcSize, style = Stroke(width * 0.6f, cap = StrokeCap.Butt, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 14f))), alpha = 0.45f)
        else ->
            drawArc(color, startDeg, sweep, false, topLeft, arcSize, style = Stroke(width, cap = StrokeCap.Round), alpha = 0.92f)
    }
}

private fun DrawScope.drawHandle(c: Offset, radius: Float, hour: Double, active: Boolean, accent: Color, fill: Color, onFill: Color) {
    val a = hourToAngle(hour)
    val p = Offset(c.x + radius * cos(a).toFloat(), c.y + radius * sin(a).toFloat())
    val r = (if (active) 14.dp else 11.dp).toPx()
    drawCircle(if (active) accent else fill, r, p)
    drawCircle(accent, r, p, style = Stroke(2.dp.toPx()))
    val bar = onFill.takeIf { !active } ?: Color.Black
    drawLine(bar, Offset(p.x - 5.dp.toPx(), p.y - 2.dp.toPx()), Offset(p.x + 5.dp.toPx(), p.y - 2.dp.toPx()), strokeWidth = 1.8f.dp.toPx(), cap = StrokeCap.Round)
    drawLine(bar, Offset(p.x - 5.dp.toPx(), p.y + 2.dp.toPx()), Offset(p.x + 5.dp.toPx(), p.y + 2.dp.toPx()), strokeWidth = 1.8f.dp.toPx(), cap = StrokeCap.Round)
}
