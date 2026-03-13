package com.example.callblocker.data

import org.junit.Assert.assertEquals
import org.junit.Test

class ConvertersTest {

    private val converters = Converters()

    // --- fromBlockingAction ---

    @Test
    fun `fromBlockingAction returns name for all values`() {
        BlockingAction.entries.forEach { action ->
            assertEquals(action.name, converters.fromBlockingAction(action))
        }
    }

    // --- toBlockingAction round-trip ---

    @Test
    fun `round-trip preserves all enum values`() {
        BlockingAction.entries.forEach { action ->
            val serialized = converters.fromBlockingAction(action)
            val deserialized = converters.toBlockingAction(serialized)
            assertEquals(action, deserialized)
        }
    }

    // --- toBlockingAction with valid strings ---

    @Test
    fun `toBlockingAction SILENT`() {
        assertEquals(BlockingAction.SILENT, converters.toBlockingAction("SILENT"))
    }

    @Test
    fun `toBlockingAction NOTIFY`() {
        assertEquals(BlockingAction.NOTIFY, converters.toBlockingAction("NOTIFY"))
    }

    @Test
    fun `toBlockingAction VOICEMAIL`() {
        assertEquals(BlockingAction.VOICEMAIL, converters.toBlockingAction("VOICEMAIL"))
    }

    // --- toBlockingAction with invalid strings defaults to NOTIFY ---

    @Test
    fun `toBlockingAction unknown string defaults to NOTIFY`() {
        assertEquals(BlockingAction.NOTIFY, converters.toBlockingAction("DELETED_MODE"))
    }

    @Test
    fun `toBlockingAction empty string defaults to NOTIFY`() {
        assertEquals(BlockingAction.NOTIFY, converters.toBlockingAction(""))
    }

    @Test
    fun `toBlockingAction lowercase string defaults to NOTIFY`() {
        assertEquals(BlockingAction.NOTIFY, converters.toBlockingAction("silent"))
    }
}
