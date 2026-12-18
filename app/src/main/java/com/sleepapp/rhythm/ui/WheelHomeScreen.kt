package com.sleepapp.rhythm.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.graphicsLayer
import com.sleepapp.rhythm.domain.WHEEL_DAYS_AHEAD
import com.sleepapp.rhythm.domain.WHEEL_DAYS_BACK
import com.sleepapp.rhythm.domain.clampCamera
import com.sleepapp.rhythm.domain.settleTarget
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import com.sleepapp.rhythm.domain.SleepSession
import com.sleepapp.rhythm.domain.moveEnd
import com.sleepapp.rhythm.domain.moveStart
import com.sleepapp.rhythm.domain.energyAt
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/** The night that ends on [day], as a session the wheel can draw, and whether the user may drag its handles. */
internal fun nightSession(day: WheelDay, now: Instant): SleepSession = when (val n = day.night) {
    is DayNight.Recorded -> n.session
    is DayNight.Missing -> n.placeholder
    is DayNight.Planned -> n.session
    is DayNight.Sleeping -> SleepSession("sleeping", n.since, maxOf(now, n.since.plusSeconds(60)), SleepSession.Source.AUTO)
}

internal fun isEditable(day: WheelDay, now: Instant): Boolean = when (val n = day.night) {
    is DayNight.Recorded, is DayNight.Missing -> true
    is DayNight.Sleeping -> Duration.between(n.since, now) >= Duration.ofMinutes(90)
    is DayNight.Planned -> false
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WheelHomeScreen(
    state: WheelState,
    zone: ZoneId,
    onNightChanged: (SleepSession) -> Unit,
    onEndSleep: (Instant) -> Unit,
    onEditNight: (session: SleepSession, canDelete: Boolean) -> Unit,
    onSettings: () -> Unit,
) {
    // Travelling: `cam` is the camera's place in days, `open` how far the tunnel has opened; at rest open is 0
    // and cam is a whole day.
    var settled by remember { mutableIntStateOf(0) }
    var cam by remember { mutableFloatStateOf(0f) }
    var open by remember { mutableFloatStateOf(0f) }
    var travelJob by remember { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()
    val selected = if (open > 0.01f) cam.roundToInt().coerceIn(-WHEEL_DAYS_BACK, WHEEL_DAYS_AHEAD) else settled
    fun beginTravel() {
        travelJob?.cancel()
        travelJob = scope.launch { animate(open, 1f, animationSpec = tween(180)) { v, _ -> open = v } }
    }
    fun glideTo(target: Int) {
        travelJob?.cancel()
        settled = target
        travelJob = scope.launch {
            launch { animate(cam, target.toFloat(), animationSpec = tween(450, easing = FastOutSlowInEasing)) { v, _ -> cam = v } }
            launch { delay(250); animate(open, 0f, animationSpec = tween(200)) { v, _ -> open = v } }
        }
    }
    val day = state.day(selected)
    val base = nightSession(day, state.now)
    val editable = isEditable(day, state.now)
    // One state object for the whole drag: the gesture keeps writing to it while the night changes underneath.
    var preview by remember { mutableStateOf<SleepSession?>(null) }
    LaunchedEffect(base, selected) { preview = null }
    val shown = preview ?: base
    val sleeping = day.night is DayNight.Sleeping
    val shownDay = if (sleeping) day else day.copy(wake = shown.end)

    fun sendEnd(s: SleepSession) { if (day.night is DayNight.Sleeping) onEndSleep(s.end) else onNightChanged(s) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Rhythm") },
                actions = { IconButton(onSettings) { Icon(Icons.Filled.Settings, contentDescription = "Settings") } },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding)) {
            WheelHeader(shownDay, shown, state, zone)
            WheelRing(
                state = state, day = shownDay, session = shown, base = base, zone = zone,
                editable = editable, sleeping = sleeping,
                onPreview = { preview = it },
                onCommit = {
                    val s = preview
                    if (s != null) { if (sleeping) onEndSleep(s.end) else onNightChanged(s) }
                },
                onTapNight = { onEditNight(base, day.night is DayNight.Recorded) },
                cam = cam, open = open,
                onTravelStart = { beginTravel() },
                onTravel = { delta -> cam = clampCamera(cam + delta).toFloat() },
                onTravelEnd = { velocity -> glideTo(settleTarget(cam.toDouble(), velocity)) },
                modifier = Modifier.fillMaxWidth().aspectRatio(1f).heightIn(max = 340.dp).padding(horizontal = 8.dp)
                    .semantics(mergeDescendants = true) {
                        contentDescription = "${dayLabel(day.date, state.now.atZone(zone).toLocalDate())}. " +
                            "Sleep ${formatClock(shown.start, zone)} to ${formatClock(shown.end, zone)}, ${formatDuration(shown.duration)}."
                        customActions = buildList {
                            if (editable && !sleeping) {
                                val q = Duration.ofMinutes(15)
                                add(CustomAccessibilityAction("Bedtime 15 minutes earlier") { onNightChanged(moveStart(shown, shown.start.minus(q))); true })
                                add(CustomAccessibilityAction("Bedtime 15 minutes later") { onNightChanged(moveStart(shown, shown.start.plus(q))); true })
                            }
                            if (editable) {
                                val q = Duration.ofMinutes(15)
                                add(CustomAccessibilityAction("Wake up 15 minutes earlier") { sendEnd(moveEnd(shown, shown.end.minus(q), state.now)); true })
                                if (!sleeping) add(CustomAccessibilityAction("Wake up 15 minutes later") { onNightChanged(moveEnd(shown, shown.end.plus(q), state.now)); true })
                            }
                            if (selected > -WHEEL_DAYS_BACK) add(CustomAccessibilityAction("Previous day") { beginTravel(); glideTo(selected - 1); true })
                            if (selected < WHEEL_DAYS_AHEAD) add(CustomAccessibilityAction("Next day") { beginTravel(); glideTo(selected + 1); true })
                        }
                    },
            )
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${dayLabel(day.date, state.now.atZone(zone).toLocalDate())} · energy through the day",
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (selected != 0) {
                    Text(
                        "Back to today",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(start = 8.dp)
                            .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(50))
                            .clickable { beginTravel(); glideTo(0) }
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                    )
                }
            }
            DayCurve(
                state = state, day = shownDay, session = shown, base = base, zone = zone,
                editable = editable && open < 0.05f,
                onPreview = { preview = it },
                onCommit = {
                    val s = preview
                    if (s != null) { if (sleeping) onEndSleep(s.end) else onNightChanged(s) }
                },
                modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).graphicsLayer { alpha = 1f - 0.65f * open },
            )
        }
    }
}

@Composable
internal fun WheelHeader(day: WheelDay, session: SleepSession, state: WheelState, zone: ZoneId) {
    val today = state.now.atZone(zone).toLocalDate()
    val (big, small) = when (val n = day.night) {
        is DayNight.Recorded, is DayNight.Missing ->
            formatDuration(session.duration) to
                (if (n is DayNight.Missing) "No night recorded, drag the arc to add it" else "${formatClock(session.start, zone)} to ${formatClock(session.end, zone)}")
        is DayNight.Sleeping -> formatDuration(Duration.between(n.since, state.now)) to "Sleeping since ${formatClock(n.since, zone)}"
        is DayNight.Planned -> formatDuration(session.duration) to "Planned, from your usual bedtime"
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp)) {
        Text(
            big, style = MaterialTheme.typography.displayMedium.copy(fontFamily = robotoFlex()),
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(small, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            WheelChip("Sleep debt ${formatDuration(state.debt)}")
            if (day.date == today) WheelChip("Energy ${energyAt(day.wake, state.now, state.debt)}")
        }
    }
}

@Composable
private fun WheelChip(text: String) {
    Text(
        text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier.background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(50)).padding(horizontal = 12.dp, vertical = 6.dp),
    )
}
