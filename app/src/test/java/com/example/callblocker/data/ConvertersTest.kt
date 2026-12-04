package com.example.callblocker.data

import org.junit.Assert.assertEquals
import org.junit.Test

class ConvertersTest {

    private val converters = Converters()

    @Test
    fun `fromBlockingAction returns name for all values`() {
        BlockingAction.entries.forEach { action ->
            assertEquals(action.name, converters.fromBlockingAction(action))
        }
    }

    @Test
    fun `round-trip preserves all enum values`() {
        BlockingAction.entries.forEach { action ->
            val serialized = converters.fromBlockingAction(action)
            val deserialized = converters.toBlockingAction(serialized)
            assertEquals(action, deserialized)
        }
    }

    @Test
    fun `toBlockingAction handles valid and invalid values`() {
        val cases = mapOf(
            "SILENT" to BlockingAction.SILENT,
            "NOTIFY" to BlockingAction.NOTIFY,
            "VOICEMAIL" to BlockingAction.VOICEMAIL,
            "DELETED_MODE" to BlockingAction.NOTIFY,
            "" to BlockingAction.NOTIFY,
            "silent" to BlockingAction.NOTIFY
        )

        cases.forEach { (value, expectedAction) ->
            assertEquals(expectedAction, converters.toBlockingAction(value))
        }
    }

    @Test
    fun `round-trip preserves all BlockReason values`() {
        BlockReason.entries.forEach { reason ->
            val serialized = converters.fromBlockReason(reason)
            val deserialized = converters.toBlockReason(serialized)
            assertEquals(reason, deserialized)
        }
    }

    @Test
    fun `toBlockReason falls back to UNKNOWN_CALLER on invalid values`() {
        assertEquals(BlockReason.ARCEP_TELEMARKETING, converters.toBlockReason("ARCEP_TELEMARKETING"))
        assertEquals(BlockReason.SPOOFED_NUMBER, converters.toBlockReason("SPOOFED_NUMBER"))
        assertEquals(BlockReason.UNKNOWN_CALLER, converters.toBlockReason("UNKNOWN_VALUE"))
        assertEquals(BlockReason.UNKNOWN_CALLER, converters.toBlockReason(""))
    }
}
