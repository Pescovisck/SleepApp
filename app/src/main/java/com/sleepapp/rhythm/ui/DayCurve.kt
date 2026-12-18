package com.sleepapp.rhythm.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.input.pointer.pointerInput
import com.sleepapp.rhythm.domain.moveEnd
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sleepapp.rhythm.domain.SleepSession
import com.sleepapp.rhythm.domain.energyCurve
import com.sleepapp.rhythm.domain.energyMarkers
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

private const val DAY_MS = 24 * 3_600_000.0

/** The selected day from 00:00 to 24:00 as a plain horizontal curve, with the sleep band and the day's peak, dip and second wind. */
@Composable
fun DayCurve(
    state: WheelState,
    day: WheelDay,
    session: SleepSession,
    base: SleepSession,
    zone: ZoneId,
    editable: Boolean,
    onPreview: (SleepSession?) -> Unit,
    onCommit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val latestBase by rememberUpdatedState(base)
    val latestNow by rememberUpdatedState(state.now)
    val latestPreview by rememberUpdatedState(onPreview)
    val latestCommit by rememberUpdatedState(onCommit)
    val latestWake by rememberUpdatedState(day.wake)
    val latestEditable by rememberUpdatedState(editable)
    val latestDay by rememberUpdatedState(day)
    val measurer = rememberTextMeasurer()
    val scheme = MaterialTheme.colorScheme
    val sleepColor = SleepIndigo
    val grid = scheme.outlineVariant
    val label = scheme.onSurfaceVariant
    val onSurface = scheme.onSurface
    val badgeFill = SleepIndigoDeep
    val badgeOn = androidx.compose.ui.graphics.Color.White
    val background = scheme.background

    Canvas(
        modifier.pointerInput(zone) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val left = 4.dp.toPx()
                val width = size.width - 2 * left
                val d = latestDay
                val dayStart = d.date.atStartOfDay(zone).toInstant()
                val wakeX = left + ((Duration.between(dayStart, latestWake).toMillis() / DAY_MS).coerceIn(0.0, 1.0) * width).toFloat()
                if (!latestEditable || kotlin.math.abs(down.position.x - wakeX) > 32.dp.toPx()) return@awaitEachGesture
                drag(down.id) { change ->
                    change.consume()
                    val hour = ((change.position.x - left) / width * 24f).coerceIn(0f, 24f).toDouble()
                    val proposed = dayStart.plusMillis((hour * 3_600_000).toLong())
                    latestPreview(moveEnd(latestBase, proposed, latestNow))
                }
                latestCommit()
            }
        },
    ) {
        val padTop = 30.dp.toPx()
        val padBottom = 22.dp.toPx()
        val left = 4.dp.toPx()
        val width = size.width - 2 * left
        val dayStart = day.date.atStartOfDay(zone).toInstant()
        val dayEnd = day.date.plusDays(1).atStartOfDay(zone).toInstant()
        fun x(t: Instant): Float = left + ((Duration.between(dayStart, t).toMillis() / DAY_MS).coerceIn(0.0, 1.0) * width).toFloat()
        val top = padTop
        val bottom = size.height - padBottom
        fun y(level: Int): Float = bottom - level / 100f * (bottom - top)

        // sleep band: the night that ended this day, and a faint dashed one for the coming night
        val wakeX = x(day.wake)
        drawRoundRect(sleepColor, Offset(left, top - 8.dp.toPx()), Size(wakeX - left, bottom - top + 14.dp.toPx()), CornerRadius(10.dp.toPx()), alpha = 0.22f)
        val bed = day.date.atTime(state.usualBedtime).atZone(zone).toInstant()
        val bedX = x(bed)
        if (bedX < left + width) {
            drawRoundRect(
                sleepColor, Offset(bedX, top - 8.dp.toPx()), Size(left + width - bedX, bottom - top + 14.dp.toPx()), CornerRadius(10.dp.toPx()),
                style = Stroke(1.5f.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))), alpha = 0.5f,
            )
        }
        for (h in 0..24 step 3) {
            val gx = left + width * h / 24f
            drawLine(grid, Offset(gx, top - 8.dp.toPx()), Offset(gx, bottom + 6.dp.toPx()), strokeWidth = 1.dp.toPx(), alpha = 0.6f)
            val m = measurer.measure("%02d".format(h % 24), TextStyle(fontSize = 10.sp, color = label))
            drawText(m, topLeft = Offset(gx - m.size.width / 2f, bottom + 8.dp.toPx()))
        }
        // the curve, anchored to the wake time
        val points = energyCurve(day.wake, state.debt, dayStart, dayEnd)
        // Levels are whole numbers; a light average and quadratic joins make the line smooth.
        val raw = points.map { p -> Offset(x(day.wake.plusSeconds(p.minutesSinceWake * 60L)), p.level.toFloat()) }
        val weights = floatArrayOf(1f, 2f, 3f, 2f, 1f)
        val smooth = raw.mapIndexed { i, o ->
            var v = 0f
            for (k in -2..2) v += raw[(i + k).coerceIn(0, raw.lastIndex)].y * weights[k + 2]
            Offset(o.x, bottom - (v / 9f) / 100f * (bottom - top))
        }
        val path = Path()
        if (smooth.isNotEmpty()) {
            path.moveTo(smooth[0].x, smooth[0].y)
            for (i in 1 until smooth.size) {
                val mid = Offset((smooth[i - 1].x + smooth[i].x) / 2f, (smooth[i - 1].y + smooth[i].y) / 2f)
                path.quadraticTo(smooth[i - 1].x, smooth[i - 1].y, mid.x, mid.y)
            }
            path.lineTo(smooth.last().x, smooth.last().y)
        }
        drawPath(path, EnergyAmber, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
        // markers
        val mk = energyMarkers(day.wake, state.debt)
        listOf(Triple("Peak", mk.peak, true), Triple("Dip", mk.dip, false), Triple("Second wind", mk.secondWind, true)).forEach { (name, t, above) ->
            if (t.isBefore(dayStart) || !t.isBefore(dayEnd)) return@forEach
            val level = com.sleepapp.rhythm.domain.energyAt(day.wake, t, state.debt)
            val p = Offset(x(t), y(level))
            drawCircle(background, 6.dp.toPx(), p)
            drawCircle(if (name == "Dip") sleepColor else EnergyAmber, 6.dp.toPx(), p, style = Stroke(2.5f.dp.toPx()))
            val m = measurer.measure("$name ${formatClock(t, zone)}", TextStyle(fontSize = 11.sp, color = onSurface, fontWeight = FontWeight.SemiBold))
            val tx = (p.x - m.size.width / 2f).coerceIn(left, left + width - m.size.width)
            drawText(m, topLeft = Offset(tx, if (above) p.y - m.size.height - 8.dp.toPx() else p.y + 8.dp.toPx()))
        }
        // now
        if (state.now >= dayStart && state.now < dayEnd) {
            val nx = x(state.now)
            drawLine(NowCoral, Offset(nx, top - 8.dp.toPx()), Offset(nx, bottom + 6.dp.toPx()), strokeWidth = 2.dp.toPx())
            drawCircle(NowCoral, 4.dp.toPx(), Offset(nx, top - 8.dp.toPx()))
        }
        // wake badge on the sleep band's edge
        val badge = measurer.measure(formatClock(day.wake, zone), TextStyle(fontSize = 12.sp, color = badgeOn, fontWeight = FontWeight.SemiBold))
        val bw = badge.size.width + 20.dp.toPx()
        val bh = 24.dp.toPx()
        val bx = (wakeX - bw / 2f).coerceIn(left, left + width - bw)
        drawRoundRect(badgeFill, Offset(bx, top - 8.dp.toPx() - bh / 2f), Size(bw, bh), CornerRadius(bh / 2f))
        drawRoundRect(sleepColor, Offset(bx, top - 8.dp.toPx() - bh / 2f), Size(bw, bh), CornerRadius(bh / 2f), style = Stroke(1.2f.dp.toPx()))
        drawText(badge, topLeft = Offset(bx + 10.dp.toPx(), top - 8.dp.toPx() - badge.size.height / 2f))
        if (editable) {
            val gy = bottom + 6.dp.toPx()
            drawCircle(badgeFill, 10.dp.toPx(), Offset(wakeX, gy))
            drawCircle(sleepColor, 10.dp.toPx(), Offset(wakeX, gy), style = Stroke(1.5f.dp.toPx()))
            drawLine(androidx.compose.ui.graphics.Color.White, Offset(wakeX - 4.dp.toPx(), gy - 2.dp.toPx()), Offset(wakeX + 4.dp.toPx(), gy - 2.dp.toPx()), strokeWidth = 1.6f.dp.toPx(), cap = StrokeCap.Round)
            drawLine(androidx.compose.ui.graphics.Color.White, Offset(wakeX - 4.dp.toPx(), gy + 2.dp.toPx()), Offset(wakeX + 4.dp.toPx(), gy + 2.dp.toPx()), strokeWidth = 1.6f.dp.toPx(), cap = StrokeCap.Round)
        }
    }
}
