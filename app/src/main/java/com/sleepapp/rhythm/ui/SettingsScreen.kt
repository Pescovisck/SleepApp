package com.sleepapp.rhythm.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import java.time.Duration
import java.time.LocalTime

/** Looks like Android's own Settings: large collapsing title, grouped rounded cards, title + summary rows. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    bedtime: LocalTime,
    need: Duration,
    healthConnected: Boolean?,
    versionName: String,
    onBedtime: (LocalTime) -> Unit,
    onNeed: (Duration) -> Unit,
    onHealthConnect: () -> Unit,
    onBattery: () -> Unit,
    onExport: () -> Unit,
    onSourceCode: () -> Unit,
    onBack: () -> Unit,
) {
    var pickingBedtime by remember { mutableStateOf(false) }
    var pickingNeed by remember { mutableStateOf(false) }
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val pageColor = MaterialTheme.colorScheme.surfaceContainer

    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        containerColor = pageColor,
        topBar = {
            LargeTopAppBar(
                title = { Text("Settings") },
                navigationIcon = { IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } },
                scrollBehavior = scroll,
                colors = TopAppBarDefaults.largeTopAppBarColors(containerColor = pageColor, scrolledContainerColor = pageColor),
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().background(pageColor).padding(padding).verticalScroll(rememberScrollState())) {
            SettingsSection("Sleep") {
                SettingsItem("🌙", "Usual bedtime", bedtime.toString(), onClick = { pickingBedtime = true })
                SettingsDivider()
                SettingsItem("⏰", "Sleep I need", formatDuration(need), onClick = { pickingNeed = true })
            }
            SettingsSection("Connections") {
                SettingsItem(
                    "❤️", "Health Connect",
                    when (healthConnected) {
                        true -> "Connected. Tap to manage"
                        false -> "Not connected. Tap to connect"
                        null -> "Checking…"
                    },
                    onClick = onHealthConnect,
                )
                SettingsDivider()
                SettingsItem("🔋", "Battery", "Keep tracking reliable overnight", onClick = onBattery)
            }
            SettingsSection("Data") {
                SettingsItem("📤", "Export signal log", "Share the last 14 nights of raw signals to help tune detection", onClick = onExport)
            }
            SettingsSection("About") {
                SettingsItem("ℹ️", "Rhythm", "Version $versionName. Free and open source (Apache 2.0)", onClick = onSourceCode)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
    if (pickingBedtime) TimeDialog(bedtime, { onBedtime(it); pickingBedtime = false }, { pickingBedtime = false })
    if (pickingNeed) NeedDialog(need, { onNeed(it); pickingNeed = false }, { pickingNeed = false })
}
