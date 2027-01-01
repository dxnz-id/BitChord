package com.music.bitchord

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsBackMotionTest {
    @Test
    fun seekFractionMapsEasedProgressBackToLinearFingerPosition() {
        assertEquals(0f, settingsSeekFraction(0f), 0.0001f)
        assertEquals(1f, settingsSeekFraction(1f), 0.0001f)
        for (progress in listOf(0.25f, 0.5f, 0.75f)) {
            val seek = settingsSeekFraction(progress)
            assertEquals(progress, SettingsSlideEasing.transform(seek), 0.001f)
        }
    }

    @Test
    fun seekFractionIsMonotonicAndClampsProgress() {
        val values = listOf(0f, 0.25f, 0.5f, 0.75f, 1f).map(::settingsSeekFraction)
        for (i in 1 until values.size) {
            assertTrue(values[i] > values[i - 1])
        }
        assertEquals(0f, settingsSeekFraction(-1f), 0.0001f)
        assertEquals(1f, settingsSeekFraction(2f), 0.0001f)
    }
}
