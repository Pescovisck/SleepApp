package com.sleepapp.rhythm.ui

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sleepapp.rhythm.domain.SleepSession
import com.sleepapp.rhythm.domain.energyAt
import com.sleepapp.rhythm.domain.energyMarkers
import com.sleepapp.rhythm.domain.threadHalfWidth
import com.sleepapp.rhythm.domain.threadHourMarks
import com.sleepapp.rhythm.domain.threadY
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/** Where the thread sits, in dp from the left edge of the screen. */
internal val THREAD_X: Dp = 108.dp
internal val CAPSULE_HALF_WIDTH: Dp = 26.dp
private const val STEP_MINUTES = 15L

/** A night being dragged: which day it belongs to and how it looks right now. */
data class ThreadPreview(val offset: Int, val session: SleepSession)

fun shownSession(day: WheelDay, now: Instant, preview: ThreadPreview?): SleepSession =
    preview?.takeIf { it.offset == day.offset }?.session ?: nightSession(day, now)

/**
 * The whole window as one tall drawing: the thread (its width and colour are the energy), sleep as hollow
 * capsules, beads at Peak/Dip/Second wind, hour marks, day boundaries and the now line.
 */
@Composable
fun ThreadCanvas(
    state: WheelState,
    zone: ZoneId,
    windowStart: Instant,
    windowEnd: Instant,
    focusOffset: Int,
    preview: ThreadPreview?,
    editing: Boolean,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer()
    val scheme = MaterialTheme.colorScheme
    val onSurface = scheme.onSurface
    val muted = scheme.onSurfaceVariant
    val grid = scheme.outlineVariant
    val line = scheme.outline
    val background = scheme.background
    val tagFill = scheme.surfaceContainerHigh
    val todayDate = state.now.atZone(zone).toLocalDate()

    Canvas(modifier) {
        val cx = THREAD_X.toPx()
        fun y(t: Instant): Float = (threadY(windowStart, t) * density).toFloat()
        val days = state.days.map { if (preview?.offset == it.offset) it.copy(wake = preview.session.end) else it }

        // hour marks down the left edge
        threadHourMarks(windowStart, windowEnd, zone).forEach { t ->
            val ty = y(t)
            drawLine(grid, Offset(6.dp.toPx(), ty), Offset(13.dp.toPx(), ty), strokeWidth = 1.dp.toPx())
            val label = measurer.measure("%02d".format(t.atZone(zone).hour), TextStyle(fontSize = 10.sp, color = muted))
            drawText(label, topLeft = Offset(17.dp.toPx(), ty - label.size.height / 2f))
        }
        // day boundaries (the tags are drawn last, above everything)
        val midnights = days.drop(1).map { it to it.date.atStartOfDay(zone).toInstant() }
        midnights.forEach { (_, at) ->
            drawLine(line, Offset(0f, y(at)), Offset(size.width, y(at)), strokeWidth = 1.5f.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f)), alpha = 0.7f)
        }

        // the thread
        days.forEachIndexed { index, day ->
            val dayStart = day.date.atStartOfDay(zone).toInstant()
            val dayEnd = day.date.plusDays(1).atStartOfDay(zone).toInstant()
            val night = shownSession(day, state.now, preview)
            val nextStart = days.getOrNull(index + 1)?.let { shownSession(it, state.now, preview).start }
                ?: day.date.atTime(state.usualBedtime).atZone(zone).toInstant()
            var t = dayStart
            while (t.isBefore(dayEnd)) {
                val t1 = minOf(t.plus(Duration.ofMinutes(STEP_MINUTES)), dayEnd)
                val mid = t.plus(Duration.between(t, t1).dividedBy(2))
                val asleep = mid.isBefore(night.end) || !mid.isBefore(nextStart)
                val level = energyAt(day.wake, mid, state.debt)
                if (asleep) {
                    drawLine(SleepIndigo, Offset(cx, y(t)), Offset(cx, y(t1)), strokeWidth = 3.dp.toPx(), alpha = 0.55f)
                } else {
                    val l0 = energyAt(day.wake, t, state.debt)
                    val l1 = energyAt(day.wake, t1, state.debt)
                    val w0 = threadHalfWidth(l0).dp.toPx()
                    val w1 = threadHalfWidth(l1).dp.toPx()
                    val path = Path().apply {
                        moveTo(cx - w0, y(t)); lineTo(cx + w0, y(t)); lineTo(cx + w1, y(t1) + 1.5f); lineTo(cx - w1, y(t1) + 1.5f); close() // a hair of overlap hides the seams
                    }
                    drawPath(path, energyColor(level))
                }
                t = t1
            }
        }

        // sleep capsules
        days.forEach { day ->
            val shown = shownSession(day, state.now, preview)
            val active = editing && preview?.offset == day.offset
            drawCapsule(day, shown, cx, ::y, measurer, active)
            if (isEditable(day, state.now)) {
                val sleeping = day.night is DayNight.Sleeping
                if (!sleeping) drawEdgeControls(y(shown.start), cx, formatClock(shown.start, zone), measurer, active)
                drawEdgeControls(y(shown.end), cx, if (sleeping) "now" else formatClock(shown.end, zone), measurer, active)
            }
        }

        // beads
        days.forEach { day ->
            val mk = energyMarkers(day.wake, state.debt)
            listOf(
                Triple("Peak", mk.peak, "best focus"),
                Triple("Dip", mk.dip, "low, take a walk"),
                Triple("Second wind", mk.secondWind, "good for admin"),
            ).forEach { (name, at, hint) ->
                if (at.isBefore(windowStart) || !at.isBefore(windowEnd)) return@forEach
                val color = if (name == "Dip") SleepIndigo else EnergyAmber
                val by = y(at)
                drawLine(color, Offset(cx + 9.dp.toPx(), by), Offset(cx + 30.dp.toPx(), by), strokeWidth = 1.5f.dp.toPx(), alpha = 0.6f)
                drawCircle(background, 7.dp.toPx(), Offset(cx, by))
                drawCircle(color, 7.dp.toPx(), Offset(cx, by), style = Stroke(3.dp.toPx()))
                val title = measurer.measure("$name ${formatClock(at, zone)}", TextStyle(fontSize = 12.5f.sp, color = onSurface, fontWeight = FontWeight.SemiBold))
                drawText(title, topLeft = Offset(cx + 36.dp.toPx(), by - title.size.height + 2.dp.toPx()))
                if (day.offset == focusOffset) {
                    val sub = measurer.measure(hint, TextStyle(fontSize = 10.sp, color = muted))
                    drawText(sub, topLeft = Offset(cx + 36.dp.toPx(), by + 2.dp.toPx()))
                }
            }
        }

        // now
        if (!state.now.isBefore(windowStart) && state.now.isBefore(windowEnd)) {
            val ny = y(state.now)
            drawLine(NowCoral, Offset(14.dp.toPx(), ny), Offset(size.width, ny), strokeWidth = 2.dp.toPx())
            drawCircle(background, 9.dp.toPx(), Offset(cx, ny))
            drawCircle(NowCoral, 6.dp.toPx(), Offset(cx, ny))
            val label = measurer.measure("now ${formatClock(state.now, zone)}", TextStyle(fontSize = 10.5f.sp, color = NowCoral))
            drawText(label, topLeft = Offset(cx + 36.dp.toPx(), ny - label.size.height - 3.dp.toPx()))
        }

        // day tags
        midnights.forEach { (day, at) ->
            val text = measurer.measure(dayLabel(day.date, todayDate), TextStyle(fontSize = 11.sp, color = onSurface, fontWeight = FontWeight.SemiBold))
            val w = text.size.width + 20.dp.toPx()
            val h = 22.dp.toPx()
            val x = size.width - w - 8.dp.toPx()
            val top = y(at) - h / 2f
            drawRoundRect(tagFill, Offset(x, top), Size(w, h), CornerRadius(h / 2f))
            drawRoundRect(line, Offset(x, top), Size(w, h), CornerRadius(h / 2f), style = Stroke(1.dp.toPx()))
            drawText(text, topLeft = Offset(x + 10.dp.toPx(), top + (h - text.size.height) / 2f))
        }
    }
}

private fun DrawScope.drawCapsule(
    day: WheelDay, s: SleepSession, cx: Float, y: (Instant) -> Float, measurer: TextMeasurer, editing: Boolean,
) {
    val top = y(s.start)
    val bottom = y(s.end)
    val half = CAPSULE_HALF_WIDTH.toPx()
    val corner = CornerRadius(half)
    val size = Size(half * 2, bottom - top)
    val topLeft = Offset(cx - half, top)
    val planned = day.night is DayNight.Planned
    val missing = day.night is DayNight.Missing
    drawRoundRect(SleepIndigoDeep, topLeft, size, corner, alpha = if (planned) 0.3f else if (editing) 0.55f else 0.92f)
    val dashes = if (missing || planned) PathEffect.dashPathEffect(floatArrayOf(14f, 10f)) else null
    drawRoundRect(SleepIndigo, topLeft, size, corner, style = Stroke((if (editing) 3.dp else 2.dp).toPx(), pathEffect = dashes), alpha = if (planned) 0.5f else 1f)
    if (!planned && size.height > 90.dp.toPx()) {
        val moon = measurer.measure("\u263E", TextStyle(fontSize = 18.sp, color = Color(0xFFCFD5FF)))
        val text = if (missing) "add" else formatDuration(s.duration)
        val style = TextStyle(fontSize = 14.sp, color = Color(0xFFE8EAFF), fontWeight = FontWeight.Bold)
        val parts = text.split(" ")
        val lines = parts.map { measurer.measure(it, style) }
        val cy = (top + bottom) / 2f
        drawText(moon, topLeft = Offset(cx - moon.size.width / 2f, cy - moon.size.height - 2.dp.toPx()))
        var ly = cy + 2.dp.toPx()
        lines.forEach { m -> drawText(m, topLeft = Offset(cx - m.size.width / 2f, ly)); ly += m.size.height }
    }
}

/** A time badge on the right border of the capsule and a grab pill on its left border, at the height [y]. */
private fun DrawScope.drawEdgeControls(y: Float, cx: Float, time: String, measurer: TextMeasurer, active: Boolean) {
    val half = CAPSULE_HALF_WIDTH.toPx()
    val h = 22.dp.toPx()
    val style = TextStyle(fontSize = 11.sp, color = Color.White, fontWeight = FontWeight.SemiBold)
    val label = measurer.measure(time, style)
    val bw = label.size.width + 18.dp.toPx()
    val bx = cx + half + 4.dp.toPx()
    drawRoundRect(SleepIndigoDeep, Offset(bx, y - h / 2f), Size(bw, h), CornerRadius(h / 2f))
    drawRoundRect(SleepIndigo, Offset(bx, y - h / 2f), Size(bw, h), CornerRadius(h / 2f), style = Stroke(if (active) 2.dp.toPx() else 1.dp.toPx()))
    drawText(label, topLeft = Offset(bx + 9.dp.toPx(), y - label.size.height / 2f))
    // grab pill
    val gw = 38.dp.toPx()
    val gx = cx - half - 4.dp.toPx() - gw
    drawRoundRect(if (active) SleepIndigo else SleepIndigoDeep, Offset(gx, y - h / 2f), Size(gw, h), CornerRadius(h / 2f))
    drawRoundRect(SleepIndigo, Offset(gx, y - h / 2f), Size(gw, h), CornerRadius(h / 2f), style = Stroke(1.2f.dp.toPx()))
    val bar = if (active) Color.Black else Color.White
    drawLine(bar, Offset(gx + gw / 2f - 6.dp.toPx(), y - 2.dp.toPx()), Offset(gx + gw / 2f + 6.dp.toPx(), y - 2.dp.toPx()), strokeWidth = 1.8f.dp.toPx(), cap = StrokeCap.Round)
    drawLine(bar, Offset(gx + gw / 2f - 6.dp.toPx(), y + 2.dp.toPx()), Offset(gx + gw / 2f + 6.dp.toPx(), y + 2.dp.toPx()), strokeWidth = 1.8f.dp.toPx(), cap = StrokeCap.Round)
}
