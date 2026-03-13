package com.example.callblocker.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreeningSettingsTest {

    @Test
    fun `default constructor has safe defaults`() {
        val defaults = ScreeningSettings()

        assertTrue(defaults.isBlockingEnabled)
        assertEquals(BlockingAction.NOTIFY, defaults.blockingMode)
        assertFalse(defaults.allowVerifiedCalls)
        assertFalse(defaults.allowIdentifiedCalls)
    }
}
