package com.sleepapp.rhythm.ui

import com.sleepapp.rhythm.R
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.RadioButton
import androidx.compose.material3.TextButton
import androidx.compose.ui.Alignment
import com.sleepapp.rhythm.data.HomeStyle
import com.sleepapp.rhythm.data.ThemeMode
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
    themeMode: ThemeMode,
    onThemeMode: (ThemeMode) -> Unit,
    homeStyle: HomeStyle,
    onHomeStyle: (HomeStyle) -> Unit,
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
    var pickingTheme by remember { mutableStateOf(false) }
    var pickingStyle by remember { mutableStateOf(false) }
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
                SettingsItem(R.drawable.ic_bedtime, "Usual bedtime", bedtime.toString(), onClick = { pickingBedtime = true })
                SettingsDivider()
                SettingsItem(R.drawable.ic_alarm, "Sleep I need", formatDuration(need), onClick = { pickingNeed = true })
            }
            SettingsSection("Appearance") {
                SettingsItem(R.drawable.ic_contrast, "Theme", themeMode.label(), onClick = { pickingTheme = true })
                SettingsDivider()
                SettingsItem(R.drawable.ic_bedtime, "Home style", homeStyle.label(), onClick = { pickingStyle = true })
            }
            SettingsSection("Connections") {
                SettingsItem(
                    R.drawable.ic_favorite, "Health Connect",
                    when (healthConnected) {
                        true -> "Connected. Tap to manage"
                        false -> "Not connected. Tap to connect"
                        null -> "Checking…"
                    },
                    onClick = onHealthConnect,
                )
                SettingsDivider()
                SettingsItem(R.drawable.ic_battery, "Battery", "Keep tracking reliable overnight", onClick = onBattery)
            }
            SettingsSection("Data") {
                SettingsItem(R.drawable.ic_share, "Export signal log", "Share the last 14 nights of raw signals to help tune detection", onClick = onExport)
            }
            SettingsSection("About") {
                SettingsItem(R.drawable.ic_info, "Rhythm", "Version $versionName. Free and open source (Apache 2.0)", onClick = onSourceCode)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
    if (pickingStyle) HomeStyleDialog(homeStyle, { onHomeStyle(it); pickingStyle = false }, { pickingStyle = false })
    if (pickingTheme) ThemeDialog(themeMode, { onThemeMode(it); pickingTheme = false }, { pickingTheme = false })
    if (pickingBedtime) TimeDialog(bedtime, { onBedtime(it); pickingBedtime = false }, { pickingBedtime = false })
    if (pickingNeed) NeedDialog(need, { onNeed(it); pickingNeed = false }, { pickingNeed = false })
}

private fun ThemeMode.label() = when (this) {
    ThemeMode.DARK -> "Dark"
    ThemeMode.LIGHT -> "Light"
    ThemeMode.SYSTEM -> "Follow system"
}

@Composable
private fun ThemeDialog(current: ThemeMode, onPick: (ThemeMode) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Theme") },
        text = {
            Column {
                ThemeMode.entries.forEach { mode ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onPick(mode) }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = mode == current, onClick = { onPick(mode) })
                        Text(mode.label(), Modifier.padding(start = 8.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

private fun HomeStyle.label() = when (this) {
    HomeStyle.TIMELINE -> "Timeline"
    HomeStyle.WHEEL -> "Wheel"
    HomeStyle.THREAD -> "Thread"
}

@Composable
private fun HomeStyleDialog(current: HomeStyle, onPick: (HomeStyle) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Home style") },
        text = {
            Column {
                HomeStyle.entries.forEach { style ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onPick(style) }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = style == current, onClick = { onPick(style) })
                        Text(style.label(), Modifier.padding(start = 8.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}
