package com.sleepapp.rhythm.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.sleepapp.rhythm.domain.SleepSession
import java.time.ZoneId

@OptIn(ExperimentalMaterial3Api::class)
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

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("Edit last night") },
                navigationIcon = { IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                edited?.let { formatDuration(it.duration) } ?: "Too long",
                style = MaterialTheme.typography.displayMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                if (edited != null) "Couldn't sleep? Move the start later." else "A night can't be longer than 16 hours.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            TonalButton({ picking = true }, Modifier.fillMaxWidth()) { Text("Fell asleep  $start") }
            TonalButton({ picking = false }, Modifier.fillMaxWidth()) { Text("Woke up  $end") }
            Button({ edited?.let(onSave) }, Modifier.fillMaxWidth(), enabled = edited != null) { Text("Save") }
            OutlinedButton(onDelete, Modifier.fillMaxWidth()) { Text("Delete this night") }
        }
    }
    picking?.let { isStart ->
        TimeDialog(
            initial = if (isStart) start else end,
            onConfirm = { if (isStart) start = it else end = it; picking = null },
            onDismiss = { picking = null },
        )
    }
}
