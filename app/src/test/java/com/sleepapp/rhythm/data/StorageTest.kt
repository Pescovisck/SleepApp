package com.sleepapp.rhythm.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.sleepapp.rhythm.domain.DetectorState
import com.sleepapp.rhythm.domain.SleepSession
import com.sleepapp.rhythm.domain.SleepSession.Source
import com.sleepapp.rhythm.domain.Signals
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.time.Duration
import java.time.Instant
import java.time.LocalTime

@RunWith(RobolectricTestRunner::class)
class StorageTest {
    @get:Rule val tmp = TemporaryFolder()
    private lateinit var db: AppDatabase
    private lateinit var repo: SessionRepository
    private lateinit var log: SignalLog
    private lateinit var settings: SettingsRepository

    private val base = Instant.parse("2026-12-10T22:00:00Z")
    private fun session(id: String, dayOffset: Long, source: Source = Source.AUTO) =
        SleepSession(id, base.plus(Duration.ofDays(dayOffset)), base.plus(Duration.ofDays(dayOffset)).plus(Duration.ofHours(7)), source)

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        repo = RoomSessionRepository(db.sessionDao())
        log = SignalLog(db.signalDao())
        val store = PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO)) {
            File(tmp.root, "settings.preferences_pb")
        }
        settings = DataStoreSettingsRepository(store)
    }

    @After fun tearDown() = db.close()

    @Test
    fun savedSessionComesBackOrdered() = runBlocking {
        repo.save(session("b", 2)); repo.save(session("a", 1))
        val got = repo.observeSince(base.minus(Duration.ofDays(1))).first()
        assertEquals(listOf("a", "b"), got.map { it.id })
        assertEquals(session("a", 1), got.first())
    }

    @Test
    fun observeSinceExcludesOlderSessions() = runBlocking {
        repo.save(session("old", -30)); repo.save(session("new", 1))
        assertEquals(listOf("new"), repo.observeSince(base).first().map { it.id })
    }

    @Test
    fun pendingSyncExcludesSynced() = runBlocking {
        repo.save(session("a", 1)); repo.save(session("b", 2))
        repo.markSynced("a")
        assertEquals(listOf("b"), repo.pendingSync().map { it.id })
    }

    @Test
    fun editClearsSyncedFlag() = runBlocking {
        repo.save(session("a", 1)); repo.markSynced("a")
        repo.save(session("a", 1).copy(source = Source.EDITED))
        assertEquals(listOf("a"), repo.pendingSync().map { it.id })
    }

    @Test
    fun deleteRemovesSession() = runBlocking {
        repo.save(session("a", 1)); repo.delete("a")
        assertTrue(repo.observeSince(base.minus(Duration.ofDays(5))).first().isEmpty())
    }

    @Test
    fun signalLogDropsOlderThanFourteenNights() = runBlocking {
        val now = Instant.parse("2026-12-17T03:00:00Z")
        log.logSignals(Signals(now.minus(Duration.ofDays(15)), false, false, true, false))
        log.logSignals(Signals(now, false, false, true, true))
        val lines = log.exportSignalLog().lines().filter { it.isNotBlank() }
        assertEquals(2, lines.size) // header + the one recent row
        assertTrue(lines[1].startsWith("2026-12-17T03:00:00Z"))
    }

    @Test
    fun settingsRoundTrip() = runBlocking {
        assertNull(settings.usualBedtime.first())
        assertEquals(Duration.ofHours(8), settings.sleepNeed.first())
        settings.setUsualBedtime(LocalTime.of(23, 15))
        settings.setSleepNeed(Duration.ofMinutes(450))
        assertEquals(LocalTime.of(23, 15), settings.usualBedtime.first())
        assertEquals(Duration.ofMinutes(450), settings.sleepNeed.first())
    }

    @Test
    fun themeModeDefaultsToDarkAndRoundTrips() = runBlocking {
        assertEquals(ThemeMode.DARK, settings.themeMode.first())
        settings.setThemeMode(ThemeMode.SYSTEM)
        assertEquals(ThemeMode.SYSTEM, settings.themeMode.first())
    }

    @Test
    fun homeStyleDefaultsToTimelineAndRoundTrips() = runBlocking {
        assertEquals(HomeStyle.TIMELINE, settings.homeStyle.first())
        settings.setHomeStyle(HomeStyle.WHEEL)
        assertEquals(HomeStyle.WHEEL, settings.homeStyle.first())
        settings.setHomeStyle(HomeStyle.THREAD)
        assertEquals(HomeStyle.THREAD, settings.homeStyle.first())
    }

    @Test
    fun detectorStateRoundTripAndClear() = runBlocking {
        val st = DetectorState(asleep = true, sessionStart = base, lastSignalAt = base)
        settings.saveDetectorState(st)
        assertEquals(st, settings.loadDetectorState())
        settings.saveDetectorState(null)
        assertNull(settings.loadDetectorState())
    }
}
