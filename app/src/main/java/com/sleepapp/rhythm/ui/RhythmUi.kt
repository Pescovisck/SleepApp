package com.sleepapp.rhythm.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import com.sleepapp.rhythm.health.HealthConnectSleepSink
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.sleepapp.rhythm.AppGraph
import com.sleepapp.rhythm.domain.SleepSession
import com.sleepapp.rhythm.data.HomeStyle
import com.sleepapp.rhythm.data.ThemeMode
import com.sleepapp.rhythm.health.syncPending
import com.sleepapp.rhythm.monitor.NightMonitorService
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

private enum class Page { HOME, SETTINGS }

@Composable
fun RhythmUi(graph: AppGraph) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val zone = remember { ZoneId.systemDefault() }
    var loaded by remember { mutableStateOf(false) }
    var bedtime by remember { mutableStateOf<LocalTime?>(null) }
    LaunchedEffect(Unit) { graph.settings.usualBedtime.collect { bedtime = it; loaded = true } }
    if (!loaded) return

    val usualBedtime = bedtime
    if (usualBedtime == null) {
        OnboardingScreen { time, need ->
            scope.launch {
                graph.settings.setSleepNeed(need)
                graph.settings.setUsualBedtime(time)
                NightMonitorService.start(context)
            }
        }
        return
    }

    LaunchedEffect(Unit) {
        NightMonitorService.start(context)
        syncPending(graph.sessions, graph.sink) // picks up nights saved before permission was granted
    }
    val viewModel = remember { HomeViewModel(graph.sessions, graph.settings, Instant::now, zone) }
    val home by viewModel.state.collectAsState(initial = null)
    val wheelViewModel = remember { WheelViewModel(graph.sessions, graph.settings, Instant::now, zone) }
    val wheel by wheelViewModel.state.collectAsState(initial = null)
    var wheelEditing by remember { mutableStateOf<Pair<SleepSession, Boolean>?>(null) }
    val need by graph.settings.sleepNeed.collectAsState(initial = Duration.ofHours(8))
    val themeMode by graph.settings.themeMode.collectAsState(initial = ThemeMode.DARK)
    val homeStyle by graph.settings.homeStyle.collectAsState(initial = HomeStyle.TIMELINE)
    var page by remember { mutableStateOf(Page.HOME) }
    var healthConnected by remember { mutableStateOf<Boolean?>(null) }
    val healthLauncher = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) {
        healthConnected = it.containsAll(HealthConnectSleepSink.PERMISSIONS)
        scope.launch { syncPending(graph.sessions, graph.sink) }
    }
    LaunchedEffect(page) { if (page == Page.SETTINGS) healthConnected = graph.sink.hasPermission() }
    val versionName = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "" }

    var editing by remember { mutableStateOf(false) }
    fun nightIn(state: HomeState): SleepSession? = when (val n = state.night) {
        is NightBlock.Recorded -> n.session
        is NightBlock.Missing -> n.placeholder
        is NightBlock.Sleeping -> null
    }

    when (page) {
        Page.HOME -> if (homeStyle != HomeStyle.TIMELINE) wheel?.let { wheelState ->
            val saveChanged: (SleepSession) -> Unit = { night -> scope.launch { saveNight(graph.sessions, graph.sink, night) } }
            val endSleep: (Instant) -> Unit = { at -> NightMonitorService.command(context, NightMonitorService.ACTION_FORCE_END, at) }
            val editNight: (SleepSession, Boolean) -> Unit = { session, canDelete -> wheelEditing = session to canDelete }
            if (homeStyle == HomeStyle.THREAD) {
                ThreadHomeScreen(wheelState, zone, saveChanged, endSleep, editNight, { page = Page.SETTINGS })
            } else {
                WheelHomeScreen(wheelState, zone, saveChanged, endSleep, editNight, { page = Page.SETTINGS })
            }
            wheelEditing?.let { (session, canDelete) ->
                NightDialog(
                    session, zone,
                    onSave = { edited -> wheelEditing = null; scope.launch { saveNight(graph.sessions, graph.sink, edited) } },
                    onDelete = if (canDelete) ({
                        wheelEditing = null
                        scope.launch {
                            graph.sessions.delete(session.id)
                            runCatching { graph.sink.delete(session.id) }
                        }
                    }) else null,
                    onDismiss = { wheelEditing = null },
                )
            }
        } else home?.let { state ->
            HomeScreen(
                state, zone,
                onNightChanged = { night -> scope.launch { saveNight(graph.sessions, graph.sink, night) } },
                onEndSleep = { at -> NightMonitorService.command(context, NightMonitorService.ACTION_FORCE_END, at) },
                onEditNight = { editing = true },
                onSettings = { page = Page.SETTINGS },
            )
            val night = nightIn(state)
            if (editing && night != null) {
                NightDialog(
                    night, zone,
                    onSave = { edited -> editing = false; scope.launch { saveNight(graph.sessions, graph.sink, edited) } },
                    onDelete = (state.night as? NightBlock.Recorded)?.let { recorded ->
                        {
                            editing = false
                            scope.launch {
                                graph.sessions.delete(recorded.session.id)
                                runCatching { graph.sink.delete(recorded.session.id) }
                            }
                        }
                    },
                    onDismiss = { editing = false },
                )
            }
        }
        Page.SETTINGS -> SettingsScreen(
            bedtime = usualBedtime,
            need = need,
            themeMode = themeMode,
            onThemeMode = { scope.launch { graph.settings.setThemeMode(it) } },
            homeStyle = homeStyle,
            onHomeStyle = { scope.launch { graph.settings.setHomeStyle(it) } },
            healthConnected = healthConnected,
            versionName = versionName,
            onBedtime = { scope.launch { graph.settings.setUsualBedtime(it) } },
            onNeed = { scope.launch { graph.settings.setSleepNeed(it) } },
            onHealthConnect = {
                when {
                    healthConnected == true ->
                        context.startActivity(HealthConnectClient.getHealthConnectManageDataIntent(context))
                    healthConnectAvailable(context) -> healthLauncher.launch(HealthConnectSleepSink.PERMISSIONS)
                    else -> openHealthConnectInstall(context)
                }
            },
            onBattery = { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) },
            onSourceCode = {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/Pescovisck/SleepApp")))
            },
            onExport = {
                scope.launch {
                    val csv = graph.signalLog.exportSignalLog()
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, csv)
                    context.startActivity(Intent.createChooser(send, "Export signal log"))
                }
            },
            onBack = { page = Page.HOME },
        )
    }
}
