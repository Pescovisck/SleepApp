package com.sleepapp.rhythm.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.sleepapp.rhythm.domain.SleepSession
import java.time.ZoneId

/** Exact start and end times for a night: the alternative to dragging. */
@Composable
fun NightDialog(
    night: SleepSession,
    zone: ZoneId,
    onSave: (SleepSession) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    var start by remember(night.id) { mutableStateOf(night.start.atZone(zone).toLocalTime().withSecond(0).withNano(0)) }
    var end by remember(night.id) { mutableStateOf(night.end.atZone(zone).toLocalTime().withSecond(0).withNano(0)) }
    var picking by remember { mutableStateOf<Boolean?>(null) } // true = start, false = end
    val edited = adjustTimes(night, start, end, zone)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(edited?.let { formatDuration(it.duration) } ?: "Too long") },
        text = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (edited == null) {
                    Text("A night can't be longer than 16 hours.", color = MaterialTheme.colorScheme.error)
                }
                MorphButton({ picking = true }, Modifier.fillMaxWidth()) { Text("Fell asleep  $start") }
                MorphButton({ picking = false }, Modifier.fillMaxWidth()) { Text("Woke up  $end") }
                onDelete?.let { TextButton(it) { Text("Delete this night") } }
            }
        },
        confirmButton = { TextButton({ edited?.let(onSave) }, enabled = edited != null) { Text("Save") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
    when (picking) {
        true -> TimeDialog(start, { start = it; picking = null }, { picking = null })
        false -> TimeDialog(end, { end = it; picking = null }, { picking = null })
        null -> {}
    }
}
