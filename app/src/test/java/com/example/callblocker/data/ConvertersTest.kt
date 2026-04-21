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
}
