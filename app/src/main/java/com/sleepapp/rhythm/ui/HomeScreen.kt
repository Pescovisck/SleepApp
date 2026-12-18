package com.sleepapp.rhythm.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.sleepapp.rhythm.domain.SleepSession
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: HomeState,
    zone: ZoneId,
    onNightChanged: (SleepSession) -> Unit,
    onEndSleep: (Instant) -> Unit,
    onEditNight: () -> Unit,
    onSettings: () -> Unit,
) {
    var now by remember { mutableStateOf(Instant.now()) }
    LaunchedEffect(Unit) { while (true) { delay(60_000); now = Instant.now() } }
    var preview by remember { mutableStateOf<SleepSession?>(null) }
    val shown = preview?.let { state.withPreview(it, now) } ?: state
    val level = shown.nowLevel

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Rhythm") },
                actions = { IconButton(onSettings) { Icon(Icons.Filled.Settings, contentDescription = "Settings") } },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding)) {
            Header(shown, zone, now, level)
            TimelineHome(state, shown, zone, now, onNightChanged, onEndSleep, onEditNight, { preview = it }, Modifier.weight(1f))
        }
    }
}

@Composable
private fun Header(state: HomeState, zone: ZoneId, now: Instant, energy: Int) {
    val (big, small) = when (val night = state.night) {
        is NightBlock.Recorded -> formatDuration(night.session.duration) to
            "Last night, ${formatClock(night.session.start, zone)} to ${formatClock(night.session.end, zone)}"
        is NightBlock.Sleeping -> formatDuration(Duration.between(night.since, now)) to "Sleeping since ${formatClock(night.since, zone)}"
        is NightBlock.Missing -> "–" to "No night recorded"
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp)) {
        Text(
            big, style = MaterialTheme.typography.displayMedium.copy(fontFamily = robotoFlex()),
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(small, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatChip("Sleep debt ${formatDuration(state.debt)}")
            StatChip("Energy $energy")
        }
    }
}

@Composable
private fun StatChip(text: String) {
    Text(
        text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier.background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(50)).padding(horizontal = 12.dp, vertical = 6.dp),
    )
}
