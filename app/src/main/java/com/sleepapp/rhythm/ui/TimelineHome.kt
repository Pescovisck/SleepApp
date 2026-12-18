package com.sleepapp.rhythm.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.sleepapp.rhythm.domain.SleepSession
import com.sleepapp.rhythm.domain.moveEnd
import com.sleepapp.rhythm.domain.moveStart
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import kotlin.math.roundToInt

private val HOUR_HEIGHT = 72.dp
private val LABEL_WIDTH = 44.dp
private val HANDLE_HEIGHT = 48.dp
private const val MIN_SLEEP_FOR_HANDLE_MINUTES = 90L

/**
 * The scrolling day: hour grid, the night as a draggable block, the energy curve, the now line.
 * Reports a changed night once, when a drag ends.
 */
@Composable
fun TimelineHome(
    state: HomeState,
    zone: ZoneId,
    now: Instant,
    onNightChanged: (SleepSession) -> Unit,
    onEndSleep: (Instant) -> Unit,
    onEditNight: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val hourPx = with(density) { HOUR_HEIGHT.toPx() }
    val axis = state.axis
    fun yOf(t: Instant): Float = Duration.between(axis.start, t).toMillis() / 3_600_000f * hourPx
    val totalHours = Duration.between(axis.start, axis.end).toHours().toInt()
    val scroll = rememberScrollState()

    BoxWithConstraints(modifier.fillMaxSize()) {
        val viewportPx = with(density) { maxHeight.toPx() }
        LaunchedEffect(axis.start) { scroll.scrollTo((yOf(now) - viewportPx / 3f).roundToInt().coerceAtLeast(0)) }

        val lineColor = MaterialTheme.colorScheme.outlineVariant
        val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
        val energyColor = EnergyAmber
        val nowColor = NowCoral
        val widthPx = with(density) { maxWidth.toPx() }
        val labelPx = with(density) { LABEL_WIDTH.toPx() }
        val blockLeft = labelPx + with(density) { 8.dp.toPx() }
        val blockWidthPx = (widthPx - blockLeft) * 0.5f
        val curveLeft = blockLeft + blockWidthPx + with(density) { 12.dp.toPx() }
        val curveWidth = widthPx - curveLeft - with(density) { 12.dp.toPx() }

        Box(Modifier.fillMaxSize().verticalScroll(scroll)) {
            Box(Modifier.fillMaxWidth().height(HOUR_HEIGHT * totalHours)) {
                // Hour grid, energy curve and now line share one canvas so they stay aligned.
                Canvas(Modifier.fillMaxSize()) {
                    for (i in 0..totalHours) {
                        val y = i * hourPx
                        drawLine(lineColor.copy(alpha = 0.5f), Offset(labelPx, y), Offset(size.width, y), strokeWidth = 1f)
                    }
                    val path = Path()
                    var first = true
                    state.curve.forEach { p ->
                        val t = state.wake.plus(Duration.ofMinutes(p.minutesSinceWake.toLong()))
                        val x = curveLeft + p.level / 100f * curveWidth
                        val y = yOf(t)
                        if (first) { path.moveTo(x, y); first = false } else path.lineTo(x, y)
                    }
                    val nowY = yOf(now)
                    val stroke = Stroke(width = 5.dp.toPx() / 2f, cap = StrokeCap.Round)
                    clipRect(top = 0f, bottom = nowY) { drawPath(path, energyColor, style = stroke) }
                    clipRect(top = nowY, bottom = size.height) { drawPath(path, energyColor.copy(alpha = 0.45f), style = stroke) }
                    drawLine(nowColor, Offset(labelPx - 6.dp.toPx(), nowY), Offset(size.width, nowY), strokeWidth = 2.dp.toPx())
                    drawCircle(nowColor, 5.dp.toPx(), Offset(labelPx - 6.dp.toPx(), nowY))
                }
                for (i in 0..totalHours) {
                    val hour = axis.instantAt(60L * i).atZone(zone).hour
                    Text(
                        "%02d".format(hour), style = MaterialTheme.typography.labelSmall, color = labelColor,
                        modifier = Modifier.width(LABEL_WIDTH - 10.dp).offset { IntOffset(0, (i * hourPx).roundToInt() - 8.dp.roundToPx()) },
                        textAlign = TextAlign.End,
                    )
                }

                EnergyChip("Peak", state.markers.peak, zone, ::yOf, curveLeft, curveWidth)
                EnergyChip("Dip", state.markers.dip, zone, ::yOf, curveLeft, curveWidth)
                EnergyChip("Second wind", state.markers.secondWind, zone, ::yOf, curveLeft, curveWidth)
                TonightMarker(state.tonight, zone, ::yOf, blockLeft, blockWidthPx)

                NightBlockView(
                    state = state, now = now, zone = zone, hourPx = hourPx, yOf = ::yOf,
                    left = blockLeft, widthPx = blockWidthPx,
                    onNightChanged = onNightChanged, onEndSleep = onEndSleep, onEditNight = onEditNight,
                )
            }
        }
    }
}

@Composable
private fun EnergyChip(
    label: String, at: Instant, zone: ZoneId, yOf: (Instant) -> Float, curveLeft: Float, curveWidth: Float,
) {
    Text(
        "$label ${formatClock(at, zone)}",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .offset { IntOffset((curveLeft + curveWidth * 0.55f).roundToInt(), yOf(at).roundToInt() - 10.dp.roundToPx()) }
            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.9f), RoundedCornerShape(8.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

@Composable
private fun TonightMarker(at: Instant, zone: ZoneId, yOf: (Instant) -> Float, left: Float, widthPx: Float) {
    val color = MaterialTheme.colorScheme.outline
    val widthDp = with(LocalDensity.current) { widthPx.toDp() }
    Text(
        "Tonight ~${formatClock(at, zone)}",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .offset { IntOffset(left.roundToInt(), yOf(at).roundToInt()) }
            .width(widthDp)
            .height(40.dp)
            .drawBehind {
                drawRoundRect(
                    color, cornerRadius = CornerRadius(14.dp.toPx()),
                    style = Stroke(width = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))),
                )
            }
            .padding(top = 10.dp),
    )
}

@Composable
private fun NightBlockView(
    state: HomeState,
    now: Instant,
    zone: ZoneId,
    hourPx: Float,
    yOf: (Instant) -> Float,
    left: Float,
    widthPx: Float,
    onNightChanged: (SleepSession) -> Unit,
    onEndSleep: (Instant) -> Unit,
    onEditNight: () -> Unit,
) {
    val night = state.night
    val sleeping = night is NightBlock.Sleeping
    val base: SleepSession = when (night) {
        is NightBlock.Recorded -> night.session
        is NightBlock.Missing -> night.placeholder
        is NightBlock.Sleeping -> SleepSession("sleeping", night.since, maxOf(now, night.since.plusSeconds(60)), SleepSession.Source.AUTO)
    }
    val missing = night is NightBlock.Missing
    var preview by remember(base) { mutableStateOf<SleepSession?>(null) }
    val shown = preview ?: base
    val axis = state.axis
    val haptics = LocalHapticFeedback.current
    val currentBase by rememberUpdatedState(base)
    val currentShown by rememberUpdatedState(shown)
    val widthDp = with(LocalDensity.current) { widthPx.toDp() }
    val heightPx = yOf(shown.end) - yOf(shown.start)
    val heightDp = with(LocalDensity.current) { heightPx.toDp() }

    fun commit(s: SleepSession) { if (sleeping) onEndSleep(s.end) else onNightChanged(s) }
    val startHandle = !sleeping
    val endHandle = !sleeping || Duration.between(base.start, now).toMinutes() >= MIN_SLEEP_FOR_HANDLE_MINUTES
    val container = MaterialTheme.colorScheme.primaryContainer
    val onContainer = MaterialTheme.colorScheme.onPrimaryContainer
    val outline = MaterialTheme.colorScheme.primary

    val actions = buildList {
        if (startHandle) {
            add(CustomAccessibilityAction("Start 15 minutes earlier") { commit(moveStart(shown, shown.start.minus(Duration.ofMinutes(15)))); true })
            add(CustomAccessibilityAction("Start 15 minutes later") { commit(moveStart(shown, shown.start.plus(Duration.ofMinutes(15)))); true })
        }
        if (endHandle) {
            add(CustomAccessibilityAction("End 15 minutes earlier") { commit(moveEnd(shown, shown.end.minus(Duration.ofMinutes(15)), now)); true })
            if (!sleeping) add(CustomAccessibilityAction("End 15 minutes later") { commit(moveEnd(shown, shown.end.plus(Duration.ofMinutes(15)), now)); true })
        }
    }

    Box(
        Modifier
            .offset { IntOffset(left.roundToInt(), yOf(shown.start).roundToInt()) }
            .width(widthDp)
            .height(heightDp)
            .semantics(mergeDescendants = true) { customActions = actions }
            .then(
                if (missing) Modifier.drawBehind {
                    drawRoundRect(
                        outline, cornerRadius = CornerRadius(20.dp.toPx()),
                        style = Stroke(width = 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(22f, 14f))),
                    )
                } else Modifier.background(container, RoundedCornerShape(20.dp)),
            )
            .then(if (sleeping) Modifier else Modifier.clickable(onClick = onEditNight)),
    ) {
        Column(Modifier.align(Alignment.Center).padding(horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                when {
                    missing -> "Drag to add last night"
                    sleeping -> "Sleeping…"
                    else -> formatDuration(shown.duration)
                },
                style = MaterialTheme.typography.titleMedium,
                color = if (missing) outline else onContainer,
                textAlign = TextAlign.Center,
            )
            Text(
                "${formatClock(shown.start, zone)} to ${if (sleeping) "now" else formatClock(shown.end, zone)}",
                style = MaterialTheme.typography.bodySmall,
                color = if (missing) MaterialTheme.colorScheme.onSurfaceVariant else onContainer,
            )
        }
        if (startHandle) Handle(Modifier.align(Alignment.TopCenter), onContainer) { edge ->
            DragEdge(
                yOf = { yOf(currentShown.start) },
                toNight = { y -> moveStart(currentBase, dragToInstant(axis, y, hourPx)) },
                current = { currentShown.start },
                changed = { preview = it; haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove) },
                done = { commit(it) },
                modifier = edge,
            )
        }
        if (endHandle) Handle(Modifier.align(Alignment.BottomCenter), onContainer) { edge ->
            DragEdge(
                yOf = { yOf(currentShown.end) },
                toNight = { y -> moveEnd(currentBase, dragToInstant(axis, y, hourPx), now) },
                current = { currentShown.end },
                changed = { preview = it; haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove) },
                done = { commit(it) },
                modifier = edge,
                endEdge = true,
            )
        }
    }
}

@Composable
private fun Handle(modifier: Modifier, color: Color, drag: @Composable (Modifier) -> Modifier) {
    val dragModifier = drag(Modifier)
    Box(modifier.fillMaxWidth().height(HANDLE_HEIGHT).then(dragModifier), contentAlignment = Alignment.Center) {
        Box(Modifier.size(width = 36.dp, height = 4.dp).background(color.copy(alpha = 0.6f), RoundedCornerShape(2.dp)))
    }
}

/** Drag on one edge: previews each new quarter hour, reports the final night when the finger lifts. */
@Composable
private fun DragEdge(
    yOf: () -> Float,
    toNight: (Float) -> SleepSession,
    current: () -> Instant,
    changed: (SleepSession) -> Unit,
    done: (SleepSession) -> Unit,
    modifier: Modifier,
    endEdge: Boolean = false,
): Modifier {
    var lastEdge by remember { mutableStateOf<Instant?>(null) }
    var latest by remember { mutableStateOf<SleepSession?>(null) }
    var y by remember { mutableStateOf(0f) }
    return modifier.pointerInput(endEdge) {
        detectVerticalDragGestures(
            onDragStart = { y = yOf(); lastEdge = current(); latest = null },
            onVerticalDrag = { change, delta ->
                change.consume()
                y += delta
                val night = toNight(y)
                val edge = if (endEdge) night.end else night.start
                if (edge != lastEdge) { lastEdge = edge; latest = night; changed(night) }
            },
            onDragEnd = { latest?.let(done) },
            onDragCancel = { latest = null },
        )
    }
}
