package com.sleepapp.rhythm.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.sleepapp.rhythm.domain.SleepSession
import java.time.Instant
import java.time.ZoneId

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
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Rhythm") },
                actions = { IconButton(onSettings) { Icon(Icons.Filled.Settings, contentDescription = "Settings") } },
            )
        },
    ) { padding ->
        Box(Modifier.padding(padding), contentAlignment = Alignment.Center) { Text("Thread") }
    }
}
