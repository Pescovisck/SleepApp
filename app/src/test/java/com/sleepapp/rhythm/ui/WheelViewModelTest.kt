package com.sleepapp.rhythm.ui

import com.sleepapp.rhythm.domain.DetectorState
import com.sleepapp.rhythm.domain.SleepSession
import com.sleepapp.rhythm.testing.FakeRepo
import com.sleepapp.rhythm.testing.FakeSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

class WheelViewModelTest {
    private val now = Instant.parse("2026-12-18T14:00:00Z")
    private val last = SleepSession("a", Instant.parse("2026-12-17T23:30:00Z"), Instant.parse("2026-12-18T07:00:00Z"), SleepSession.Source.AUTO)

    @Test fun `shows last night as recorded`() = runBlocking {
        val repo = FakeRepo().apply { save(last) }
        val vm = WheelViewModel(repo, FakeSettings(), { now }, ZoneOffset.UTC, flowOf(Unit))
        assertEquals(DayNight.Recorded(last), vm.state.first().day(0).night)
    }

    @Test fun `shows today as sleeping while the detector says asleep`() = runBlocking {
        val since = Instant.parse("2026-12-18T13:00:00Z")
        val settings = FakeSettings().apply { state = DetectorState(asleep = true, sessionStart = since) }
        val vm = WheelViewModel(FakeRepo(), settings, { now }, ZoneOffset.UTC, flowOf(Unit))
        assertEquals(DayNight.Sleeping(since), vm.state.first().day(0).night)
    }

    @Test fun `an empty history shows missing nights in the past`() = runBlocking {
        val vm = WheelViewModel(FakeRepo(), FakeSettings(), { now }, ZoneOffset.UTC, flowOf(Unit))
        assertTrue(vm.state.first().day(-1).night is DayNight.Missing)
    }
}
