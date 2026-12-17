package com.sleepapp.rhythm.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.sleepapp.rhythm.domain.energyAt
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: HomeState,
    zone: ZoneId,
    onEdit: () -> Unit,
    onSettings: () -> Unit,
    onSleepNow: () -> Unit,
    onImUp: () -> Unit,
) {
    var now by remember { mutableStateOf(Instant.now()) }
    LaunchedEffect(Unit) { while (true) { delay(60_000); now = Instant.now() } }
    val level = energyAt(state.wake, now, state.debt)
    val minutes = Duration.between(state.wake, now).toMinutes().toFloat()

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("Rhythm") },
                actions = { IconButton(onSettings) { Icon(Icons.Filled.Settings, contentDescription = "Settings") } },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                val last = state.lastNight
                StatCard("Last night", last?.let { formatDuration(it.duration) } ?: "–", Modifier.weight(1f)) {
                    if (last != null) {
                        Text("${formatClock(last.start, zone)} to ${formatClock(last.end, zone)}", style = MaterialTheme.typography.bodyMedium)
                        TextButton(onEdit) { Text("Edit") }
                    } else {
                        Text("No night yet", style = MaterialTheme.typography.bodyMedium)
                    }
                }
                StatCard("Sleep debt", formatDuration(state.debt), Modifier.weight(1f)) {
                    Text("last 14 nights", style = MaterialTheme.typography.bodyMedium)
                }
            }
            ElevatedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Today's energy", style = MaterialTheme.typography.titleMedium)
                    Text("$level", style = MaterialTheme.typography.displayMedium, color = MaterialTheme.colorScheme.primary)
                    EnergyChart(state.curve, minutes, Modifier.fillMaxWidth().height(160.dp).padding(vertical = 8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        Marker("Peak", formatClock(state.markers.peak, zone))
                        Marker("Dip", formatClock(state.markers.dip, zone))
                        Marker("Second wind", formatClock(state.markers.secondWind, zone))
                    }
                }
            }
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                TonalButton(onSleepNow, Modifier.weight(1f).fillMaxHeight()) { Text("I'm going to sleep now", textAlign = TextAlign.Center) }
                TonalButton(onImUp, Modifier.weight(1f).fillMaxHeight()) { Text("I'm up", textAlign = TextAlign.Center) }
            }
        }
    }
}

@Composable
private fun StatCard(title: String, value: String, modifier: Modifier, extra: @Composable () -> Unit) {
    ElevatedCard(modifier) {
        Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                value, style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(vertical = 4.dp),
            )
            extra()
        }
    }
}

@Composable
private fun Marker(label: String, time: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("~$time", style = MaterialTheme.typography.titleSmall)
    }
}
