package com.sleepapp.rhythm.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import java.time.Duration
import com.sleepapp.rhythm.domain.moveEnd
import com.sleepapp.rhythm.domain.moveStart
import com.sleepapp.rhythm.domain.threadInstant
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.sleepapp.rhythm.domain.SleepSession
import com.sleepapp.rhythm.domain.WHEEL_DAYS_AHEAD
import com.sleepapp.rhythm.domain.WHEEL_DAYS_BACK
import com.sleepapp.rhythm.domain.threadFocusOffset
import com.sleepapp.rhythm.domain.threadY
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThreadHomeScreen(
    state: WheelState,
    zone: ZoneId,
    onNightChanged: (SleepSession) -> Unit,
    onEndSleep: (Instant) -> Unit,
    onEditNight: (session: SleepSession, canDelete: Boolean) -> Unit,
    onSettings: () -> Unit,
) {
    val density = LocalDensity.current
    val today = state.now.atZone(zone).toLocalDate()
    val windowStart = state.day(-WHEEL_DAYS_BACK).date.atStartOfDay(zone).toInstant()
    val windowEnd = state.day(WHEEL_DAYS_AHEAD).date.plusDays(1).atStartOfDay(zone).toInstant()
    val totalDp = threadY(windowStart, windowEnd).dp
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    // One state object for the whole drag, written by the gesture and read by the drawing.
    var preview by remember { mutableStateOf<ThreadPreview?>(null) }
    var editing by remember { mutableStateOf(false) }
    LaunchedEffect(state.days) { preview = null }
    val latestState by rememberUpdatedState(state)
    val latestPreview by rememberUpdatedState(preview)
    val latestNightChanged by rememberUpdatedState(onNightChanged)
    val latestEndSleep by rememberUpdatedState(onEndSleep)
    val latestEditNight by rememberUpdatedState(onEditNight)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Rhythm") },
                actions = { IconButton(onSettings) { Icon(Icons.Filled.Settings, contentDescription = "Settings") } },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            // The header follows the day under the upper third of the screen, with a dragged night applied live.
            var viewportDp by remember { mutableStateOf(600.0) }
            val focus = threadFocusOffset(windowStart, scroll.value / density.density.toDouble(), viewportDp, today, zone)
            val focusDay = state.day(focus).let { d -> preview?.takeIf { it.offset == d.offset }?.let { p -> d.copy(wake = p.session.end) } ?: d }
            WheelHeader(focusDay, shownSession(focusDay, state.now, preview), state, zone)

            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                viewportDp = maxHeight.value.toDouble()
                val viewportPx = with(density) { maxHeight.toPx() }
                val nowTarget = (threadY(windowStart, state.now) * density.density - viewportPx / 3f).roundToInt().coerceAtLeast(0)
                LaunchedEffect(windowStart) { scroll.scrollTo(nowTarget) }

                Box(Modifier.fillMaxSize().verticalScroll(scroll)) {
                    ThreadCanvas(
                        state = state, zone = zone, windowStart = windowStart, windowEnd = windowEnd,
                        focusOffset = focus, preview = preview, editing = editing,
                        modifier = Modifier.fillMaxWidth().height(totalDp)
                            .semantics {
                                val fs = shownSession(focusDay, state.now, preview)
                                contentDescription = "${dayLabel(focusDay.date, today)}. Sleep ${formatClock(fs.start, zone)} to ${formatClock(fs.end, zone)}, ${formatDuration(fs.duration)}."
                                if (isEditable(focusDay, state.now)) {
                                    val q = Duration.ofMinutes(15)
                                    val base = nightSession(focusDay, state.now)
                                    customActions = buildList {
                                        if (focusDay.night !is DayNight.Sleeping) {
                                            add(CustomAccessibilityAction("Bedtime 15 minutes earlier") { onNightChanged(moveStart(base, base.start.minus(q))); true })
                                            add(CustomAccessibilityAction("Bedtime 15 minutes later") { onNightChanged(moveStart(base, base.start.plus(q))); true })
                                        }
                                        add(CustomAccessibilityAction("Wake up 15 minutes earlier") {
                                            val moved = moveEnd(base, base.end.minus(q), state.now)
                                            if (focusDay.night is DayNight.Sleeping) onEndSleep(moved.end) else onNightChanged(moved); true
                                        })
                                        if (focusDay.night !is DayNight.Sleeping) add(CustomAccessibilityAction("Wake up 15 minutes later") { onNightChanged(moveEnd(base, base.end.plus(q), state.now)); true })
                                    }
                                }
                            }
                            .pointerInput(zone, windowStart) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val st = latestState
                                val cxPx = THREAD_X.toPx()
                                val reach = 28.dp.toPx()
                                fun yPx(t: Instant) = (threadY(windowStart, t) * density.density).toFloat()
                                var hit: Triple<WheelDay, Boolean, SleepSession>? = null // day, isStart, shown night
                                var tapped: WheelDay? = null
                                if (kotlin.math.abs(down.position.x - cxPx) <= 64.dp.toPx()) {
                                    for (d in st.days) {
                                        if (!isEditable(d, st.now)) continue
                                        val s = shownSession(d, st.now, latestPreview)
                                        val top = yPx(s.start)
                                        val bottom = yPx(s.end)
                                        when {
                                            d.night !is DayNight.Sleeping && kotlin.math.abs(down.position.y - top) <= reach -> { hit = Triple(d, true, s); break }
                                            kotlin.math.abs(down.position.y - bottom) <= reach -> { hit = Triple(d, false, s); break }
                                            down.position.y in top..bottom && kotlin.math.abs(down.position.x - cxPx) <= CAPSULE_HALF_WIDTH.toPx() -> tapped = d
                                        }
                                    }
                                }
                                if (hit != null) {
                                    val (day, isStart, shown) = hit
                                    val base = nightSession(day, st.now)
                                    val edgeY = if (isStart) yPx(shown.start) else yPx(shown.end)
                                    val grab = down.position.y - edgeY
                                    val slop = awaitVerticalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
                                    if (slop != null) {
                                        editing = true
                                        try {
                                            verticalDrag(slop.id) { change ->
                                                change.consume()
                                                val proposed = threadInstant(windowStart, ((change.position.y - grab) / density.density).toDouble())
                                                val moved = if (isStart) moveStart(base, proposed) else moveEnd(base, proposed, st.now)
                                                preview = ThreadPreview(day.offset, moved)
                                            }
                                        } finally {
                                            editing = false
                                        }
                                        latestPreview?.let { p ->
                                            if (day.night is DayNight.Sleeping) latestEndSleep(p.session.end) else latestNightChanged(p.session)
                                        }
                                    }
                                } else if (tapped != null) {
                                    val up = waitForUpOrCancellation()
                                    if (up != null && (up.position - down.position).getDistance() < viewConfiguration.touchSlop) {
                                        latestEditNight(nightSession(tapped, st.now), tapped.night is DayNight.Recorded)
                                    }
                                }
                            }
                        },
                    )
                }
                if (abs(scroll.value - nowTarget) > viewportPx * 0.6f) {
                    Text(
                        "Back to now",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp)
                            .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(50))
                            .clickable { scope.launch { scroll.animateScrollTo(nowTarget) } }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }
        }
    }
}
