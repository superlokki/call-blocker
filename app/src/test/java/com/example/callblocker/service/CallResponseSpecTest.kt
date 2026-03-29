package com.example.callblocker.service

import com.example.callblocker.data.BlockingAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CallResponseSpecTest {

    // --- allow() ---

    @Test
    fun `allow does not disallow call`() {
        val spec = CallResponseSpec.allow()
        assertFalse(spec.disallowCall)
    }

    @Test
    fun `allow does not reject call`() {
        val spec = CallResponseSpec.allow()
        assertFalse(spec.rejectCall)
    }

    @Test
    fun `allow does not skip call log`() {
        val spec = CallResponseSpec.allow()
        assertFalse(spec.skipCallLog)
    }

    @Test
    fun `allow does not skip notification`() {
        val spec = CallResponseSpec.allow()
        assertFalse(spec.skipNotification)
    }

    @Test
    fun `allow does not silence call`() {
        val spec = CallResponseSpec.allow()
        assertFalse(spec.silenceCall)
    }

    // --- reject(SILENT) ---

    @Test
    fun `reject SILENT disallows call`() {
        val spec = CallResponseSpec.reject(BlockingAction.SILENT)
        assertTrue(spec.disallowCall)
    }

    @Test
    fun `reject SILENT does not actively reject so caller hears ringing`() {
        val spec = CallResponseSpec.reject(BlockingAction.SILENT)
        assertFalse(spec.rejectCall)
    }

    @Test
    fun `reject SILENT skips notification`() {
        val spec = CallResponseSpec.reject(BlockingAction.SILENT)
        assertTrue(spec.skipNotification)
    }

    @Test
    fun `reject SILENT silences call`() {
        val spec = CallResponseSpec.reject(BlockingAction.SILENT)
        assertTrue(spec.silenceCall)
    }

    @Test
    fun `reject SILENT skips call log`() {
        val spec = CallResponseSpec.reject(BlockingAction.SILENT)
        assertTrue(spec.skipCallLog)
    }

    // --- reject(NOTIFY) ---

    @Test
    fun `reject NOTIFY disallows call`() {
        val spec = CallResponseSpec.reject(BlockingAction.NOTIFY)
        assertTrue(spec.disallowCall)
    }

    @Test
    fun `reject NOTIFY does not actively reject so caller hears ringing`() {
        val spec = CallResponseSpec.reject(BlockingAction.NOTIFY)
        assertFalse(spec.rejectCall)
    }

    @Test
    fun `reject NOTIFY does not skip notification`() {
        val spec = CallResponseSpec.reject(BlockingAction.NOTIFY)
        assertFalse(spec.skipNotification)
    }

    @Test
    fun `reject NOTIFY silences call`() {
        val spec = CallResponseSpec.reject(BlockingAction.NOTIFY)
        assertTrue(spec.silenceCall)
    }

    // --- reject(VOICEMAIL) ---

    @Test
    fun `reject VOICEMAIL disallows call`() {
        val spec = CallResponseSpec.reject(BlockingAction.VOICEMAIL)
        assertTrue(spec.disallowCall)
    }

    @Test
    fun `reject VOICEMAIL actively rejects so carrier routes to voicemail immediately`() {
        val spec = CallResponseSpec.reject(BlockingAction.VOICEMAIL)
        assertTrue(spec.rejectCall)
    }

    @Test
    fun `reject VOICEMAIL does not skip notification`() {
        val spec = CallResponseSpec.reject(BlockingAction.VOICEMAIL)
        assertFalse(spec.skipNotification)
    }

    @Test
    fun `reject VOICEMAIL silences call`() {
        val spec = CallResponseSpec.reject(BlockingAction.VOICEMAIL)
        assertTrue(spec.silenceCall)
    }

    // --- All modes skip call log ---

    @Test
    fun `all reject modes skip call log`() {
        BlockingAction.entries.forEach { mode ->
            val spec = CallResponseSpec.reject(mode)
            assertTrue("$mode should skip call log", spec.skipCallLog)
        }
    }

    // --- All modes disallow and silence ---

    @Test
    fun `all reject modes disallow and silence call`() {
        BlockingAction.entries.forEach { mode ->
            val spec = CallResponseSpec.reject(mode)
            assertTrue("$mode should disallow call", spec.disallowCall)
            assertTrue("$mode should silence call", spec.silenceCall)
        }
    }

    // --- Only VOICEMAIL actively rejects (carrier routes to voicemail immediately) ---

    @Test
    fun `only VOICEMAIL mode actively rejects`() {
        BlockingAction.entries.forEach { mode ->
            val spec = CallResponseSpec.reject(mode)
            assertEquals(
                "$mode rejectCall mismatch",
                mode == BlockingAction.VOICEMAIL,
                spec.rejectCall
            )
        }
    }

    // --- Only SILENT skips notification ---

    @Test
    fun `only SILENT mode skips notification`() {
        BlockingAction.entries.forEach { mode ->
            val spec = CallResponseSpec.reject(mode)
            assertEquals(
                "$mode skipNotification mismatch",
                mode == BlockingAction.SILENT,
                spec.skipNotification
            )
        }
    }
}
