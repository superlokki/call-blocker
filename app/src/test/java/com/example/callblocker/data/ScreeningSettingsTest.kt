package com.example.callblocker.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreeningSettingsTest {

    private fun assertSettings(
        settings: ScreeningSettings,
        isBlockingEnabled: Boolean,
        blockingMode: BlockingAction,
        allowVerifiedCalls: Boolean,
        filterMode: FilterMode = FilterMode.ALL_UNKNOWN
    ) {
        assertEquals(isBlockingEnabled, settings.isBlockingEnabled)
        assertEquals(blockingMode, settings.blockingMode)
        assertEquals(allowVerifiedCalls, settings.allowVerifiedCalls)
        assertEquals(filterMode, settings.filterMode)
    }

    @Test
    fun `default constructor has safe defaults`() {
        assertSettings(
            settings = ScreeningSettings(),
            isBlockingEnabled = true,
            blockingMode = BlockingAction.NOTIFY,
            allowVerifiedCalls = false
        )
    }

    @Test
    fun `fail-open error default has blocking disabled`() {
        // This is the error default used by SettingsRepository.screeningSettings
        // when DataStore fails — blocking MUST be disabled to prevent call blocking on errors
        assertSettings(
            settings = ScreeningSettings(isBlockingEnabled = false),
            isBlockingEnabled = false,
            blockingMode = BlockingAction.NOTIFY,
            allowVerifiedCalls = false
        )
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
        assertSettings(
            settings = ScreeningSettings(
                isBlockingEnabled = false,
                blockingMode = BlockingAction.VOICEMAIL,
                allowVerifiedCalls = true,
                filterMode = FilterMode.ARCEP_AND_SUSPECTS
            ),
            isBlockingEnabled = false,
            blockingMode = BlockingAction.VOICEMAIL,
            allowVerifiedCalls = true,
            filterMode = FilterMode.ARCEP_AND_SUSPECTS
        )
    }
}
