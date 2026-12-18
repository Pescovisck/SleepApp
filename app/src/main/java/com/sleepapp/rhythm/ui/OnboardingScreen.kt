package com.sleepapp.rhythm.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.ui.res.painterResource
import com.sleepapp.rhythm.R

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import com.sleepapp.rhythm.health.HealthConnectSleepSink
import java.time.Duration
import java.time.LocalTime

/** One question per screen, centred, with progress at the top and Back/Next at the bottom. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnboardingScreen(onDone: (LocalTime, Duration) -> Unit) {
    val context = LocalContext.current
    var stepIndex by rememberSaveable { mutableIntStateOf(0) }
    val step = OnboardingStep.entries[stepIndex]
    val time = rememberTimePickerState(23, 0, is24Hour = true)
    var needMinutes by rememberSaveable { mutableIntStateOf(480) }
    var healthGranted by rememberSaveable { mutableStateOf(false) }
    var notificationsGranted by rememberSaveable {
        mutableStateOf(
            Build.VERSION.SDK_INT < 33 ||
                context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED,
        )
    }
    LaunchedEffect(Unit) { healthGranted = HealthConnectSleepSink(context).hasPermission() }
    val healthLauncher = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) {
        healthGranted = it.containsAll(HealthConnectSleepSink.PERMISSIONS)
    }
    val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        notificationsGranted = it
    }

    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 24.dp, vertical = 16.dp)) {
        Text(
            "Step ${stepIndex + 1} of ${OnboardingStep.entries.size}",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
        )
        LinearProgressIndicator(
            progress = { (stepIndex + 1f) / OnboardingStep.entries.size },
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        )
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            when (step) {
                OnboardingStep.BEDTIME -> {
                    StepTitle(R.drawable.ic_bedtime, "What time do you usually go to bed?", "We only watch your phone around this time.")
                    TimePicker(time)
                }
                OnboardingStep.NEED -> {
                    StepTitle(R.drawable.ic_alarm, "How much sleep do you need?", "Most adults feel best with 7 to 9 hours.")
                    NeedStepper(Duration.ofMinutes(needMinutes.toLong()), { needMinutes = it.toMinutes().toInt() })
                }
                OnboardingStep.HEALTH -> {
                    StepTitle(
                        R.drawable.ic_favorite, "Save your sleep to Health Connect",
                        "Your nights show up in Google Health next to your exercise. We only write sleep.",
                    )
                    if (healthGranted) {
                        DoneMark("Connected")
                    } else {
                        MorphButton(onClick = {
                            if (healthConnectAvailable(context)) healthLauncher.launch(HealthConnectSleepSink.PERMISSIONS)
                            else openHealthConnectInstall(context)
                        }) { Text("Connect Health Connect") }
                        Text(
                            "You can also do this later in Settings.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 12.dp),
                        )
                    }
                }
                OnboardingStep.SUMMARY -> {
                    StepTitle(R.drawable.ic_notifications, "Morning summary", "A quiet notification when you wake up, so you can fix the times in one tap.")
                    if (notificationsGranted) {
                        DoneMark("Turned on")
                    } else {
                        MorphButton(onClick = { notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }) {
                            Text("Allow notifications")
                        }
                    }
                }
                OnboardingStep.FINISH -> {
                    StepTitle(
                        R.drawable.ic_battery, "Keep tracking reliable",
                        "Some phones stop background apps at night. Set Rhythm to \"Unrestricted\" in battery settings so it keeps watching.",
                    )
                    MorphButton(onClick = {
                        context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                    }) { Text("Open battery settings") }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                step.previous()?.let { TextButton({ stepIndex = it.ordinal }) { Text("Back") } }
            }
            val next = step.next()
            MorphButton(
                primary = true,
                onClick = {
                    if (next != null) stepIndex = next.ordinal
                    else onDone(LocalTime.of(time.hour, time.minute), Duration.ofMinutes(needMinutes.toLong()))
                },
            ) { Text(if (next != null) "Next" else "Start tracking") }
        }
    }
}

@Composable
private fun StepTitle(@DrawableRes icon: Int, title: String, subtitle: String) {
    Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary)
    Text(
        title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center,
        modifier = Modifier.padding(top = 16.dp),
    )
    Text(
        subtitle, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 8.dp, bottom = 24.dp),
    )
}

@Composable
private fun DoneMark(label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(painterResource(R.drawable.ic_check), contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Text(label, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
    }
}
