package com.sleepapp.rhythm.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.sleepapp.rhythm.domain.DetectorState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.Duration
import java.time.LocalTime

enum class ThemeMode { DARK, LIGHT, SYSTEM }

/** Which drawing of the home screen to show. */
enum class HomeStyle { TIMELINE, WHEEL, THREAD }

interface SettingsRepository {
    val themeMode: Flow<ThemeMode>
    val homeStyle: Flow<HomeStyle>
    suspend fun setHomeStyle(s: HomeStyle)
    suspend fun setThemeMode(m: ThemeMode)
    /** Null until onboarding has asked the user for their usual bedtime. */
    val usualBedtime: Flow<LocalTime?>
    val sleepNeed: Flow<Duration>
    suspend fun setUsualBedtime(t: LocalTime)
    suspend fun setSleepNeed(d: Duration)
    suspend fun saveDetectorState(s: DetectorState?)
    suspend fun loadDetectorState(): DetectorState?
}

class DataStoreSettingsRepository(private val store: DataStore<Preferences>) : SettingsRepository {
    private val bedtimeKey = intPreferencesKey("bedtime_minute_of_day")
    private val needKey = intPreferencesKey("sleep_need_minutes")
    private val themeKey = stringPreferencesKey("theme_mode")
    private val homeStyleKey = stringPreferencesKey("home_style")
    private val stateKey = stringPreferencesKey("detector_state")

    override val usualBedtime: Flow<LocalTime?> =
        store.data.map { p -> p[bedtimeKey]?.let { LocalTime.of(it / 60, it % 60) } }

    override val sleepNeed: Flow<Duration> =
        store.data.map { p -> Duration.ofMinutes((p[needKey] ?: DEFAULT_NEED_MINUTES).toLong()) }

    override val themeMode: Flow<ThemeMode> =
        store.data.map { p -> ThemeMode.entries.firstOrNull { it.name == p[themeKey] } ?: ThemeMode.DARK }

    override val homeStyle: Flow<HomeStyle> =
        store.data.map { p -> HomeStyle.entries.firstOrNull { it.name == p[homeStyleKey] } ?: HomeStyle.TIMELINE }

    override suspend fun setHomeStyle(s: HomeStyle) {
        store.edit { it[homeStyleKey] = s.name }
    }

    override suspend fun setThemeMode(m: ThemeMode) {
        store.edit { it[themeKey] = m.name }
    }

    override suspend fun setUsualBedtime(t: LocalTime) {
        store.edit { it[bedtimeKey] = t.hour * 60 + t.minute }
    }

    override suspend fun setSleepNeed(d: Duration) {
        store.edit { it[needKey] = d.toMinutes().toInt() }
    }

    override suspend fun saveDetectorState(s: DetectorState?) {
        store.edit { if (s == null) it.remove(stateKey) else it[stateKey] = s.encode() }
    }

    override suspend fun loadDetectorState(): DetectorState? =
        store.data.first()[stateKey]?.let(DetectorState::decode)

    private companion object { const val DEFAULT_NEED_MINUTES = 480 }
}
