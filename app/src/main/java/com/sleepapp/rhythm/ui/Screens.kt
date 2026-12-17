package com.sleepapp.rhythm.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import com.sleepapp.rhythm.domain.SleepSession
import com.sleepapp.rhythm.domain.energyAt
import com.sleepapp.rhythm.health.HealthConnectSleepSink
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

private val MIN_NEED = Duration.ofHours(5)
private val MAX_NEED = Duration.ofHours(11)
private val NEED_STEP = Duration.ofMinutes(15)

@Composable
private fun Screen(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) { content() }
}

@Composable
private fun NeedStepper(need: Duration, onChange: (Duration) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedButton(onClick = { onChange((need - NEED_STEP).coerceAtLeast(MIN_NEED)) }) { Text("−") }
        Text(formatDuration(need), style = MaterialTheme.typography.titleLarge)
        OutlinedButton(onClick = { onChange((need + NEED_STEP).coerceAtMost(MAX_NEED)) }) { Text("+") }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(initial: LocalTime, onConfirm: (LocalTime) -> Unit, onDismiss: () -> Unit) {
    val state = rememberTimePickerState(initial.hour, initial.minute, is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton({ onConfirm(LocalTime.of(state.hour, state.minute)) }) { Text("OK") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
        text = { TimePicker(state) },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnboardingScreen(onDone: (LocalTime, Duration) -> Unit) {
    val context = LocalContext.current
    val time = rememberTimePickerState(23, 0, is24Hour = true)
    var need by remember { mutableStateOf(Duration.ofHours(8)) }
    val healthLauncher = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) {}
    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    Screen {
        Text("Welcome", style = MaterialTheme.typography.headlineMedium)
        Text("What time do you usually go to bed?")
        TimePicker(time)
        Text("How much sleep do you need?")
        NeedStepper(need) { need = it }
        Button(onClick = {
            if (HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE) {
                healthLauncher.launch(HealthConnectSleepSink.PERMISSIONS)
            } else {
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=com.google.android.apps.healthdata")),
                )
            }
        }, modifier = Modifier.fillMaxWidth()) { Text("Allow saving sleep to Health Connect") }
        if (Build.VERSION.SDK_INT >= 33) {
            OutlinedButton(
                onClick = { notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Allow the morning summary") }
        }
        TextButton(onClick = { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }) {
            Text("Keep tracking reliable: battery settings")
        }
        Button(
            onClick = { onDone(LocalTime.of(time.hour, time.minute), need) },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Start tracking") }
    }
}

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
    Screen {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Rhythm", style = MaterialTheme.typography.headlineMedium)
            TextButton(onSettings) { Text("Settings") }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text("Last night")
                val last = state.lastNight
                Text(last?.let { formatDuration(it.duration) } ?: "No night recorded yet", style = MaterialTheme.typography.headlineLarge)
                if (last != null) {
                    Text("${formatClock(last.start, zone)} to ${formatClock(last.end, zone)}")
                    TextButton(onEdit) { Text("Edit") }
                }
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text("Sleep debt (last 14 nights)")
                Text(formatDuration(state.debt), style = MaterialTheme.typography.headlineLarge)
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text("Today's energy: $level now")
                EnergyChart(state.curve, minutes, Modifier.fillMaxWidth().height(160.dp))
                Text(
                    "Peak ~${formatClock(state.markers.peak, zone)}   Dip ~${formatClock(state.markers.dip, zone)}   " +
                        "Second wind ~${formatClock(state.markers.secondWind, zone)}",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onSleepNow) { Text("I'm going to sleep now") }
            OutlinedButton(onImUp) { Text("I'm up") }
        }
    }
}

@Composable
fun EditSessionScreen(
    session: SleepSession,
    zone: ZoneId,
    onSave: (SleepSession) -> Unit,
    onDelete: () -> Unit,
    onBack: () -> Unit,
) {
    var start by remember(session.id) { mutableStateOf(session.start.atZone(zone).toLocalTime().withSecond(0).withNano(0)) }
    var end by remember(session.id) { mutableStateOf(session.end.atZone(zone).toLocalTime().withSecond(0).withNano(0)) }
    var picking by remember { mutableStateOf<Boolean?>(null) } // true = start, false = end
    val edited = adjustTimes(session, start, end, zone)
    Screen {
        Text("Edit last night", style = MaterialTheme.typography.headlineMedium)
        Text("Couldn't sleep? Move the start later.")
        OutlinedButton({ picking = true }, Modifier.fillMaxWidth()) { Text("Fell asleep: $start") }
        OutlinedButton({ picking = false }, Modifier.fillMaxWidth()) { Text("Woke up: $end") }
        Text(edited?.let { "Total ${formatDuration(it.duration)}" } ?: "A night can't be longer than 16 hours")
        Button({ edited?.let(onSave) }, Modifier.fillMaxWidth(), enabled = edited != null) { Text("Save") }
        OutlinedButton(onDelete, Modifier.fillMaxWidth()) { Text("Delete this night") }
        TextButton(onBack) { Text("Cancel") }
    }
    picking?.let { isStart ->
        TimeDialog(
            initial = if (isStart) start else end,
            onConfirm = { if (isStart) start = it else end = it; picking = null },
            onDismiss = { picking = null },
        )
    }
}

@Composable
fun SettingsScreen(
    bedtime: LocalTime,
    need: Duration,
    onBedtime: (LocalTime) -> Unit,
    onNeed: (Duration) -> Unit,
    onExport: () -> Unit,
    onBack: () -> Unit,
) {
    var picking by remember { mutableStateOf(false) }
    Screen {
        Text("Settings", style = MaterialTheme.typography.headlineMedium)
        OutlinedButton({ picking = true }, Modifier.fillMaxWidth()) { Text("Usual bedtime: $bedtime") }
        Text("Sleep I need")
        NeedStepper(need, onNeed)
        OutlinedButton(onExport, Modifier.fillMaxWidth()) { Text("Export signal log (for tuning)") }
        Spacer(Modifier.height(8.dp))
        TextButton(onBack) { Text("Back") }
    }
    if (picking) TimeDialog(bedtime, { onBedtime(it); picking = false }, { picking = false })
}
