package com.sleepapp.rhythm.monitor

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.sleepapp.rhythm.AppGraph
import com.sleepapp.rhythm.RhythmApp
import com.sleepapp.rhythm.domain.DetectorConfig
import com.sleepapp.rhythm.domain.Signals
import com.sleepapp.rhythm.domain.SleepSession
import com.sleepapp.rhythm.domain.learnBedtime
import com.sleepapp.rhythm.domain.relevantWindow
import com.sleepapp.rhythm.ui.MorningNotifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

/**
 * Stays alive while tracking is on, but only samples inside the night window.
 * It wakes on screen/power events and on an alarm about every 5 minutes (a
 * once-a-minute cadence would need a wake lock and drain the battery).
 */
class NightMonitorService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mutex = Mutex()
    private var runner: NightRunner? = null
    private val sampler by lazy { SignalSampler(this) }

    private val events = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = requestTick()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val channel = NotificationChannel(CHANNEL_ID, "Sleep tracking", NotificationManager.IMPORTANCE_MIN)
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Sleep tracking is on")
            .setSmallIcon(android.R.drawable.ic_menu_recent_history)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .build()
        // specialUse only exists from Android 14; older versions take the type declared in the manifest.
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        else ServiceInfo.FOREGROUND_SERVICE_TYPE_MANIFEST
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
        }
        ContextCompat.registerReceiver(this, events, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_FORCE_START -> scope.launch { mutex.withLock { activeRunner()?.forceStart(Instant.now()) } }
            ACTION_FORCE_END -> {
                val at = intent.getLongExtra(EXTRA_AT, -1L).takeIf { it > 0 }?.let(Instant::ofEpochMilli) ?: Instant.now()
                scope.launch { mutex.withLock { activeRunner()?.forceEnd(at) } }
            }
            else -> requestTick()
        }
        return START_STICKY
    }

    override fun onDestroy() {
        unregisterReceiver(events)
        scope.cancel()
        super.onDestroy()
    }

    private fun requestTick() {
        scope.launch { mutex.withLock { tick() } }
    }

    private suspend fun activeRunner(): NightRunner? {
        val graph = (application as RhythmApp).graph
        if (graph.settings.usualBedtime.first() == null) return null // onboarding not finished
        return runner ?: NightRunner.create(
            DetectorConfig(), { UUID.randomUUID().toString() },
            graph.sessions, graph.settings, graph.sink, graph.signalLog,
            onSaved = { afterNightSaved(graph, it) },
        ).also { runner = it }
    }

    /** Morning summary, then nudge the usual bedtime toward how the user really sleeps. */
    private suspend fun afterNightSaved(graph: AppGraph, session: SleepSession) {
        MorningNotifier(this).post(session)
        val zone = ZoneId.systemDefault()
        val recent = graph.sessions.observeSince(session.end.minus(Duration.ofDays(14))).first()
        graph.settings.usualBedtime.first()?.let { graph.settings.setUsualBedtime(learnBedtime(it, recent, zone)) }
    }

    private suspend fun tick() {
        val graph = (application as RhythmApp).graph
        val bedtime = graph.settings.usualBedtime.first()
        val active = activeRunner()
        if (bedtime == null || active == null) {
            stopSelf()
            return
        }

        val now = Instant.now()
        val window = relevantWindow(now, bedtime, ZoneId.systemDefault())
        if (!now.isBefore(window.start) && now.isBefore(window.end)) {
            active.tick(sampleAwake(now))
            scheduleAlarm(minOf(now.plus(TICK_EVERY), window.end))
        } else {
            active.windowClosed(now)
            scheduleAlarm(window.start)
        }
    }

    /** Sensor reads take a few seconds; hold the CPU awake just long enough to finish them. */
    private suspend fun sampleAwake(now: Instant): Signals {
        val lock = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "rhythm:sample")
        lock.acquire(WAKE_LOCK_MAX_MS)
        try {
            return sampler.sample(now)
        } finally {
            if (lock.isHeld) lock.release()
        }
    }

    private fun scheduleAlarm(at: Instant) {
        val intent = Intent(this, NightMonitorService::class.java).setAction(ACTION_TICK)
        val pending = PendingIntent.getService(this, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        getSystemService(AlarmManager::class.java)
            .setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toEpochMilli(), pending)
    }

    companion object {
        const val ACTION_TICK = "com.sleepapp.rhythm.TICK"
        const val ACTION_FORCE_START = "com.sleepapp.rhythm.FORCE_START"
        const val ACTION_FORCE_END = "com.sleepapp.rhythm.FORCE_END"
        const val EXTRA_AT = "com.sleepapp.rhythm.AT"
        private const val CHANNEL_ID = "tracking"
        private const val NOTIFICATION_ID = 1
        private val TICK_EVERY: Duration = Duration.ofMinutes(5)
        private const val WAKE_LOCK_MAX_MS = 15_000L

        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, NightMonitorService::class.java))
        }

        /** [at] lets the caller end a sleep at an earlier moment than now. */
        fun command(context: Context, action: String, at: Instant? = null) {
            val intent = Intent(context, NightMonitorService::class.java).setAction(action)
            if (at != null) intent.putExtra(EXTRA_AT, at.toEpochMilli())
            ContextCompat.startForegroundService(context, intent)
        }
    }
}
