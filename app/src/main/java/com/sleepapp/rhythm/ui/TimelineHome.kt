package com.sleepapp.rhythm.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.verticalDrag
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
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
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
import androidx.compose.ui.res.painterResource
import com.sleepapp.rhythm.R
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
    shown: HomeState,
    zone: ZoneId,
    now: Instant,
    onNightChanged: (SleepSession) -> Unit,
    onEndSleep: (Instant) -> Unit,
    onEditNight: () -> Unit,
    onPreview: (SleepSession?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val hourPx = with(density) { HOUR_HEIGHT.toPx() }
    val axis = state.axis
    fun yOf(t: Instant): Float = Duration.between(axis.start, t).toMillis() / 3_600_000f * hourPx
    val totalHours = Duration.between(axis.start, axis.end).toHours().toInt()
    val scroll = rememberScrollState()
    // Every local midnight on the axis, so the days can be told apart.
    val today = now.atZone(zone).toLocalDate()
    val midnights = remember(axis, zone) {
        generateSequence(axis.start.atZone(zone).toLocalDate().plusDays(1)) { it.plusDays(1) }
            .map { it to it.atStartOfDay(zone).toInstant() }
            .takeWhile { !it.second.isAfter(axis.end) }
            .toList()
    }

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
        val blockWidthPx = widthPx - blockLeft - with(density) { 12.dp.toPx() }
        val curveLeft = blockLeft + with(density) { 12.dp.toPx() }
        val curveWidth = widthPx - curveLeft - with(density) { 12.dp.toPx() }

        Box(Modifier.fillMaxSize().verticalScroll(scroll)) {
            Box(Modifier.fillMaxWidth().height(HOUR_HEIGHT * totalHours)) {
                // Hour grid, energy curve and now line share one canvas so they stay aligned.
                Canvas(Modifier.fillMaxSize()) {
                    for (i in 0..totalHours) {
                        val y = i * hourPx
                        drawLine(lineColor.copy(alpha = 0.5f), Offset(labelPx, y), Offset(size.width, y), strokeWidth = 1f)
                    }
                    val raw = shown.curve.map { p ->
                        Offset(curveLeft + p.level / 100f * curveWidth, yOf(shown.wake.plus(Duration.ofMinutes(p.minutesSinceWake.toLong()))))
                    }
                    // Levels are whole numbers, which shows as tiny steps; a light moving average evens them out.
                    val weights = floatArrayOf(1f, 2f, 3f, 2f, 1f)
                    val points = raw.mapIndexed { i, o ->
                        var x = 0f
                        for (k in -2..2) x += raw[(i + k).coerceIn(0, raw.lastIndex)].x * weights[k + 2]
                        Offset(x / 9f, o.y)
                    }
                    // Quadratic curves through the midpoints of neighbouring samples round off every corner.
                    val path = Path()
                    if (points.isNotEmpty()) {
                        path.moveTo(points[0].x, points[0].y)
                        for (i in 1 until points.size) {
                            val mid = Offset((points[i - 1].x + points[i].x) / 2f, (points[i - 1].y + points[i].y) / 2f)
                            path.quadraticTo(points[i - 1].x, points[i - 1].y, mid.x, mid.y)
                        }
                        path.lineTo(points.last().x, points.last().y)
                    }
                    val nowY = yOf(now)
                    val stroke = Stroke(width = 3.5.dp.toPx(), cap = StrokeCap.Round)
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

                for (day in -1L..1L) {
                    listOf("Peak" to shown.markers.peak, "Dip" to shown.markers.dip, "Second wind" to shown.markers.secondWind)
                        .forEach { (label, t) ->
                            val at = t.plus(Duration.ofHours(24 * day))
                            if (!at.isBefore(axis.start) && !at.isAfter(axis.end)) EnergyChip(label, at, zone, ::yOf)
                        }
                }
                TonightMarker(state.tonight, zone, ::yOf, blockLeft, blockWidthPx)

                NightBlockView(
                    state = state, now = now, zone = zone, hourPx = hourPx, yOf = ::yOf,
                    left = blockLeft, widthPx = blockWidthPx,
                    onNightChanged = onNightChanged, onEndSleep = onEndSleep, onEditNight = onEditNight, onPreview = onPreview,
                )
                midnights.forEach { (date, at) -> DayTag(dayLabel(date, today), yOf(at)) }
            }
        }
    }
}

@Composable
private fun EnergyChip(label: String, at: Instant, zone: ZoneId, yOf: (Instant) -> Float) {
    Box(Modifier.fillMaxWidth().offset { IntOffset(0, yOf(at).roundToInt() - 12.dp.roundToPx()) }) {
        Text(
            "$label ${formatClock(at, zone)}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 8.dp)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f), RoundedCornerShape(8.dp))
                .padding(horizontal = 6.dp, vertical = 3.dp),
        )
    }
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

private enum class Edge { START, END }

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
    onPreview: (SleepSession?) -> Unit,
) {
    val night = state.night
    val sleeping = night is NightBlock.Sleeping
    val missing = night is NightBlock.Missing
    val base: SleepSession = when (night) {
        is NightBlock.Recorded -> night.session
        is NightBlock.Missing -> night.placeholder
        is NightBlock.Sleeping -> SleepSession("sleeping", night.since, maxOf(now, night.since.plusSeconds(60)), SleepSession.Source.AUTO)
    }
    // Not keyed on `base`: the drag coroutine below lives across recompositions and must keep writing to
    // the very same state object the screen reads, or the block stops following the finger.
    var preview by remember { mutableStateOf<SleepSession?>(null) }
    LaunchedEffect(base) { preview = null }
    var dragging by remember { mutableStateOf<Edge?>(null) }
    val shown = preview ?: base
    // Tell the screen about the dragged night so the header and the energy curve follow it live.
    LaunchedEffect(preview) { onPreview(preview) }
    val axis = state.axis
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val startHandle = !sleeping
    val endHandle = !sleeping || Duration.between(base.start, now).toMinutes() >= MIN_SLEEP_FOR_HANDLE_MINUTES

    fun commit(s: SleepSession) { if (sleeping) onEndSleep(s.end) else onNightChanged(s) }
    val currentBase by rememberUpdatedState(base)
    val currentShown by rememberUpdatedState(shown)
    val currentNow by rememberUpdatedState(now)
    val currentYOf by rememberUpdatedState(yOf)
    val currentCommit by rememberUpdatedState(::commit)
    val grabPx = with(density) { 28.dp.toPx() }

    val container = MaterialTheme.colorScheme.primaryContainer
    val onContainer = MaterialTheme.colorScheme.onPrimaryContainer
    val outline = MaterialTheme.colorScheme.primary
    val widthDp = with(density) { widthPx.toDp() }
    val editing = dragging != null
    // While an edge is held the block turns light with a border; on release it settles back to solid.
    val fill by animateColorAsState(if (editing) container.copy(alpha = 0.3f) else container, label = "blockFill")
    val borderWidth by animateDpAsState(if (editing) 2.dp else 0.dp, label = "blockBorder")
    val heightDp = with(density) { (yOf(shown.end) - yOf(shown.start)).coerceAtLeast(0f).toDp() }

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

    // Dragging is read here, on a layer that never moves, with absolute positions. Reading it on the edge
    // that is being resized made the finger and the edge chase each other and the screen jump.
    Box(
        Modifier.fillMaxSize().pointerInput(startHandle, endHandle, hourPx) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val s = currentShown
                val topY = currentYOf(s.start)
                val bottomY = currentYOf(s.end)
                val inside = down.position.x in left..(left + widthPx)
                val edge = when {
                    !inside -> null
                    startHandle && kotlin.math.abs(down.position.y - topY) <= grabPx -> Edge.START
                    endHandle && kotlin.math.abs(down.position.y - bottomY) <= grabPx -> Edge.END
                    else -> null
                } ?: return@awaitEachGesture
                val grab = down.position.y - if (edge == Edge.START) topY else bottomY
                var lastEdge: Instant? = null
                var latest: SleepSession? = null
                val slop = awaitVerticalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() } ?: return@awaitEachGesture
                dragging = edge
                try {
                verticalDrag(slop.id) { change ->
                    change.consume()
                    val proposed = dragToInstant(axis, change.position.y - grab, hourPx)
                    val moved = if (edge == Edge.START) moveStart(currentBase, proposed) else moveEnd(currentBase, proposed, currentNow)
                    val movedEdge = if (edge == Edge.START) moved.start else moved.end
                    latest = moved
                    preview = moved
                    if (movedEdge != lastEdge) {
                        lastEdge = movedEdge
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                }
                } finally { dragging = null }
                latest?.let { currentCommit(it) }
            }
        },
    ) {
        Box(
            Modifier
                .offset { IntOffset(left.roundToInt(), yOf(shown.start).roundToInt()) }
                .width(widthDp)
                .height(heightDp)
                .semantics(mergeDescendants = true) { customActions = actions }
                .then(
                    if (missing && !editing) Modifier.drawBehind {
                        drawRoundRect(
                            outline, cornerRadius = CornerRadius(20.dp.toPx()),
                            style = Stroke(width = 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(22f, 14f))),
                        )
                    } else Modifier.background(fill, RoundedCornerShape(20.dp)).then(if (borderWidth > 0.1.dp) Modifier.border(borderWidth, outline, RoundedCornerShape(20.dp)) else Modifier),
                )
                .then(if (sleeping) Modifier else Modifier.clickable(onClick = onEditNight)),
        ) {
            if (missing || sleeping) {
                Text(
                    if (missing) "Drag to add last night" else "Sleeping…",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (missing) outline else onContainer,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.Center).padding(horizontal = 8.dp),
                )
            } else {
                Text(
                    formatDuration(shown.duration),
                    style = MaterialTheme.typography.displayMedium.copy(fontFamily = robotoFlex(wdth = 125f, slnt = 0f, wght = 650)),
                    color = onContainer,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.Center).padding(horizontal = 8.dp),
                )
            }
        }
        // Times and grab handles sit on the border itself, half in and half out of the block.
        val rightX = left + widthPx
        EdgeBadge(formatClock(shown.start, zone), left + 16.dp.toPxLocal(density), yOf(shown.start), editing, missing)
        EdgeBadge(if (sleeping) "now" else formatClock(shown.end, zone), left + 16.dp.toPxLocal(density), yOf(shown.end), editing, missing)
        if (startHandle) GrabHandle(rightX - 16.dp.toPxLocal(density) - 44.dp.toPxLocal(density), yOf(shown.start), editing)
        if (endHandle) GrabHandle(rightX - 16.dp.toPxLocal(density) - 44.dp.toPxLocal(density), yOf(shown.end), editing)
    }
}

private fun androidx.compose.ui.unit.Dp.toPxLocal(density: androidx.compose.ui.unit.Density): Float = with(density) { toPx() }

private val BADGE_HEIGHT = 28.dp

/** A start or end time that sits on the border of the block. */
@Composable
private fun EdgeBadge(text: String, x: Float, y: Float, editing: Boolean, dashed: Boolean) {
    val border = MaterialTheme.colorScheme.primary
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = Modifier
            .offset { IntOffset(x.roundToInt(), y.roundToInt() - (BADGE_HEIGHT / 2).roundToPx()) }
            .height(BADGE_HEIGHT)
            .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(50))
            .border(if (editing || dashed) 2.dp else 1.dp, border, RoundedCornerShape(50))
            .padding(horizontal = 12.dp)
            .wrapContentHeight(Alignment.CenterVertically),
    )
}

/** A small pill with a grip icon: the place to hold and drag an edge. */
@Composable
private fun GrabHandle(x: Float, y: Float, editing: Boolean) {
    Box(
        Modifier
            .offset { IntOffset(x.roundToInt(), y.roundToInt() - (BADGE_HEIGHT / 2).roundToPx()) }
            .size(width = 44.dp, height = BADGE_HEIGHT)
            .background(
                if (editing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer,
                RoundedCornerShape(50),
            )
            .border(1.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(50)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painterResource(R.drawable.ic_drag_handle), contentDescription = null,
            tint = if (editing) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(20.dp),
        )
    }
}

/** Names the day that starts at this midnight line. */
@Composable
private fun DayTag(text: String, y: Float) {
    // Drawn above the night block so the boundary stays visible across it.
    Box(Modifier.fillMaxWidth().offset { IntOffset(0, y.roundToInt() - 1.dp.roundToPx()) }.height(2.dp).background(MaterialTheme.colorScheme.outline.copy(alpha = 0.85f)))
    Box(Modifier.fillMaxWidth().offset { IntOffset(0, y.roundToInt() - 11.dp.roundToPx()) }) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 4.dp)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(8.dp))
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                .padding(horizontal = 8.dp, vertical = 2.dp),
        )
    }
}
