package com.sleepapp.rhythm.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.sleepapp.rhythm.domain.SleepSession
import com.sleepapp.rhythm.domain.WHEEL_DAYS_AHEAD
import com.sleepapp.rhythm.domain.WHEEL_DAYS_BACK
import com.sleepapp.rhythm.domain.threadFocusOffset
import com.sleepapp.rhythm.domain.threadY
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.roundToInt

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
    val density = LocalDensity.current
    val today = state.now.atZone(zone).toLocalDate()
    val windowStart = state.day(-WHEEL_DAYS_BACK).date.atStartOfDay(zone).toInstant()
    val windowEnd = state.day(WHEEL_DAYS_AHEAD).date.plusDays(1).atStartOfDay(zone).toInstant()
    val totalDp = threadY(windowStart, windowEnd).dp
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    var preview by remember { mutableStateOf<ThreadPreview?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Rhythm") },
                actions = { IconButton(onSettings) { Icon(Icons.Filled.Settings, contentDescription = "Settings") } },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            // The header follows the day under the upper third of the screen, with a dragged night applied live.
            var viewportDp by remember { mutableStateOf(600.0) }
            val focus = threadFocusOffset(windowStart, scroll.value / density.density.toDouble(), viewportDp, today, zone)
            val focusDay = state.day(focus).let { d -> preview?.takeIf { it.offset == d.offset }?.let { p -> d.copy(wake = p.session.end) } ?: d }
            WheelHeader(focusDay, shownSession(focusDay, state.now, preview), state, zone)

            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                viewportDp = maxHeight.value.toDouble()
                val viewportPx = with(density) { maxHeight.toPx() }
                val nowTarget = (threadY(windowStart, state.now) * density.density - viewportPx / 3f).roundToInt().coerceAtLeast(0)
                LaunchedEffect(windowStart) { scroll.scrollTo(nowTarget) }

                Box(Modifier.fillMaxSize().verticalScroll(scroll)) {
                    ThreadCanvas(
                        state = state, zone = zone, windowStart = windowStart, windowEnd = windowEnd,
                        focusOffset = focus, preview = preview, editing = false,
                        modifier = Modifier.fillMaxWidth().height(totalDp),
                    )
                }
                if (abs(scroll.value - nowTarget) > viewportPx * 0.6f) {
                    Text(
                        "Back to now",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp)
                            .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(50))
                            .clickable { scope.launch { scroll.animateScrollTo(nowTarget) } }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }
        }
    }
}
