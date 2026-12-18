package com.sleepapp.rhythm.ui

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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.sleepapp.rhythm.domain.SleepSession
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
    var selected by remember { mutableIntStateOf(0) }
    val day = state.day(selected)
    val base = nightSession(day, state.now)
    val editable = isEditable(day, state.now)
    // One state object for the whole drag: the gesture keeps writing to it while the night changes underneath.
    var preview by remember { mutableStateOf<SleepSession?>(null) }
    LaunchedEffect(base, selected) { preview = null }
    val shown = preview ?: base
    val sleeping = day.night is DayNight.Sleeping
    val shownDay = if (sleeping) day else day.copy(wake = shown.end)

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
                modifier = Modifier.fillMaxWidth().aspectRatio(1f).heightIn(max = 340.dp).padding(horizontal = 8.dp),
            )
            Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                Text(
                    "${dayLabel(day.date, state.now.atZone(zone).toLocalDate())} · energy through the day",
                    style = MaterialTheme.typography.titleSmall,
                )
                if (selected != 0) {
                    Text(
                        "Back to today",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.align(Alignment.CenterEnd)
                            .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(50))
                            .clickable { selected = 0 }
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                    )
                }
            }
            DayCurve(
                state = state, day = shownDay, session = shown, zone = zone,
                modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun WheelHeader(day: WheelDay, session: SleepSession, state: WheelState, zone: ZoneId) {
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
