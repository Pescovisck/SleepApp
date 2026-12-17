package com.sleepapp.rhythm.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Shown by Health Connect when it asks why the app wants sleep access (also for "view permission usage"). */
class PermissionsRationaleActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Column(Modifier.safeDrawingPadding().padding(16.dp)) {
                    Text("Why Rhythm asks for sleep access", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "\nRhythm detects when you fall asleep and wake up from your phone's screen, motion and light " +
                            "sensors, and saves each night to Health Connect so it shows up in Google Health.\n\n" +
                            "It only writes sleep sessions. It never reads your other health data, and nothing leaves " +
                            "your phone except what you let Health Connect store.",
                    )
                }
            }
        }
    }
}
