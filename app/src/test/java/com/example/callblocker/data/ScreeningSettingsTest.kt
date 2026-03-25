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

    @Test
    fun `fail-open error default has blocking disabled`() {
        // This is the error default used by SettingsRepository.screeningSettings
        // when DataStore fails — blocking MUST be disabled to prevent call blocking on errors
        val errorDefault = ScreeningSettings(isBlockingEnabled = false)

        assertFalse(errorDefault.isBlockingEnabled)
        assertEquals(BlockingAction.NOTIFY, errorDefault.blockingMode)
        assertFalse(errorDefault.allowVerifiedCalls)
        assertFalse(errorDefault.allowIdentifiedCalls)
    }

    @Test
    fun `normal default differs from error default on isBlockingEnabled`() {
        val normalDefault = ScreeningSettings()
        val errorDefault = ScreeningSettings(isBlockingEnabled = false)

        assertTrue(normalDefault.isBlockingEnabled)
        assertFalse(errorDefault.isBlockingEnabled)
    }

    @Test
    fun `custom values are preserved through construction`() {
        val settings = ScreeningSettings(
            isBlockingEnabled = false,
            blockingMode = BlockingAction.VOICEMAIL,
            allowVerifiedCalls = true,
            allowIdentifiedCalls = true
        )

        assertFalse(settings.isBlockingEnabled)
        assertEquals(BlockingAction.VOICEMAIL, settings.blockingMode)
        assertTrue(settings.allowVerifiedCalls)
        assertTrue(settings.allowIdentifiedCalls)
    }
}
