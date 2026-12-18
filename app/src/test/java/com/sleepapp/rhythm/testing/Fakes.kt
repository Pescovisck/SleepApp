package com.sleepapp.rhythm.testing

import com.sleepapp.rhythm.data.SessionRepository
import com.sleepapp.rhythm.data.SettingsRepository
import com.sleepapp.rhythm.data.HomeStyle
import com.sleepapp.rhythm.data.SignalDao
import com.sleepapp.rhythm.data.ThemeMode
import com.sleepapp.rhythm.data.SignalEntity
import com.sleepapp.rhythm.domain.DetectorState
import com.sleepapp.rhythm.domain.SleepSession
import com.sleepapp.rhythm.health.SleepSink
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import java.time.Duration
import java.time.Instant
import java.time.LocalTime

class FakeRepo : SessionRepository {
    val sessions = linkedMapOf<String, SleepSession>()
    val synced = mutableSetOf<String>()
    override suspend fun save(s: SleepSession) { sessions[s.id] = s; synced.remove(s.id) }
    override suspend fun delete(id: String) { sessions.remove(id); synced.remove(id) }
    override fun observeSince(from: Instant): Flow<List<SleepSession>> = flowOf(sessions.values.toList())
    override suspend fun pendingSync() = sessions.values.filter { it.id !in synced }
    override suspend fun markSynced(id: String) { synced += id }
}

class FakeSink(var permitted: Boolean = true) : SleepSink {
    val stored = linkedMapOf<String, SleepSession>() // keyed by id, like Health Connect's clientRecordId
    var writes = 0
    var failNext = false
    override suspend fun hasPermission() = permitted
    override suspend fun write(s: SleepSession) {
        if (failNext) { failNext = false; throw IllegalStateException("boom") }
        writes++; stored[s.id] = s
    }
    override suspend fun delete(id: String) { stored.remove(id) }
}

class FakeSettings : SettingsRepository {
    override val usualBedtime = MutableStateFlow<LocalTime?>(LocalTime.of(23, 0))
    override val sleepNeed = MutableStateFlow(Duration.ofHours(8))
    override val themeMode = MutableStateFlow(ThemeMode.DARK)
    override val homeStyle = MutableStateFlow(HomeStyle.TIMELINE)
    override suspend fun setHomeStyle(s: HomeStyle) { homeStyle.value = s }
    var state: DetectorState? = null
    override suspend fun setThemeMode(m: ThemeMode) { themeMode.value = m }
    override suspend fun setUsualBedtime(t: LocalTime) { usualBedtime.value = t }
    override suspend fun setSleepNeed(d: Duration) { sleepNeed.value = d }
    override suspend fun saveDetectorState(s: DetectorState?) { state = s }
    override suspend fun loadDetectorState() = state
}

class FakeSignalDao : SignalDao {
    val rows = mutableListOf<SignalEntity>()
    override suspend fun insert(e: SignalEntity) { rows += e }
    override suspend fun deleteBefore(beforeMillis: Long) { rows.removeAll { it.atMillis < beforeMillis } }
    override suspend fun all() = rows.sortedBy { it.atMillis }
}
