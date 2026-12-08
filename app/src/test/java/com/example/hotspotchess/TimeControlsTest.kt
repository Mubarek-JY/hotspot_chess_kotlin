package com.example.hotspotchess

import com.example.hotspotchess.data.AppSettings
import com.example.hotspotchess.data.TimeControls
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TimeControlsTest {
    @Test
    fun presetsAndDefaultsAreConsistent() {
        assertEquals(TimeControls.LABELS.size, TimeControls.MINUTES.size)
        assertTrue(TimeControls.DEFAULT_MINUTES in TimeControls.MINUTES)
        assertTrue(30 in TimeControls.MINUTES)
        assertEquals(0L, TimeControls.UNLIMITED_MS)
        TimeControls.MINUTES.forEachIndexed { index, minutes ->
            assertEquals("${minutes}m", TimeControls.LABELS[index])
            assertEquals(index, TimeControls.indexOf(minutes))
            assertEquals(minutes, TimeControls.minutesAt(index))
            assertEquals(minutes * 60_000L, TimeControls.millisecondsAt(index))
        }
    }

    @Test
    fun outOfRangeValuesFallBackToDefault() {
        val defaultIdx = TimeControls.MINUTES.indexOf(TimeControls.DEFAULT_MINUTES)
        assertEquals(defaultIdx, TimeControls.indexOf(-1))
        assertEquals(defaultIdx, TimeControls.indexOf(42))
        assertEquals(TimeControls.DEFAULT_MINUTES, TimeControls.minutesAt(-1))
        assertEquals(TimeControls.DEFAULT_MINUTES, TimeControls.minutesAt(TimeControls.MINUTES.size))
        assertEquals(TimeControls.DEFAULT_MINUTES * 60_000L, TimeControls.millisecondsAt(-1))
        assertEquals(TimeControls.DEFAULT_MINUTES * 60_000L, TimeControls.millisecondsAt(99))
    }

    @Test
    fun appSettingsComputesIndexAndMillisFromDefaultTime() {
        val defaults = AppSettings()
        assertEquals(TimeControls.DEFAULT_MINUTES, defaults.defaultTimeMinutes)
        assertEquals(2, defaults.defaultTimeIndex)
        assertEquals(300_000L, defaults.defaultTimeMs)

        val tenMin = AppSettings(defaultTimeMinutes = 10)
        assertEquals(3, tenMin.defaultTimeIndex)
        assertEquals(600_000L, tenMin.defaultTimeMs)

        val invalid = AppSettings(defaultTimeMinutes = 99)
        assertEquals(2, invalid.defaultTimeIndex)
        assertEquals(300_000L, invalid.defaultTimeMs)
    }
}
