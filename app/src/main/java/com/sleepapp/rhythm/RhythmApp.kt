package com.sleepapp.rhythm

import android.app.Application
import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import com.sleepapp.rhythm.data.AppDatabase
import com.sleepapp.rhythm.data.DataStoreSettingsRepository
import com.sleepapp.rhythm.data.RoomSessionRepository
import com.sleepapp.rhythm.data.SessionRepository
import com.sleepapp.rhythm.data.SettingsRepository
import com.sleepapp.rhythm.data.SignalLog
import com.sleepapp.rhythm.health.HealthConnectSleepSink
import com.sleepapp.rhythm.health.SleepSink
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File

/** Hand-wired dependencies; small enough not to need a DI framework. */
class AppGraph(context: Context) {
    private val db = Room.databaseBuilder(context, AppDatabase::class.java, "rhythm.db").build()
    val sessions: SessionRepository = RoomSessionRepository(db.sessionDao())
    val signalLog = SignalLog(db.signalDao())
    val settings: SettingsRepository = DataStoreSettingsRepository(
        PreferenceDataStoreFactory.create(scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)) {
            File(context.filesDir, "settings.preferences_pb")
        },
    )
    val sink: SleepSink = HealthConnectSleepSink(context)
}

class RhythmApp : Application() {
    val graph by lazy { AppGraph(this) }
}
