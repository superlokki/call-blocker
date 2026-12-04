package com.example.callblocker.service

import com.example.callblocker.data.BlockingAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CallResponseSpecTest {
    private data class ExpectedResponse(
        val disallowCall: Boolean,
        val rejectCall: Boolean,
        val skipCallLog: Boolean,
        val skipNotification: Boolean,
        val silenceCall: Boolean
    )

    private fun assertSpec(
        spec: CallResponseSpec,
        expected: ExpectedResponse
    ) {
        assertEquals(expected.disallowCall, spec.disallowCall)
        assertEquals(expected.rejectCall, spec.rejectCall)
        assertEquals(expected.skipCallLog, spec.skipCallLog)
        assertEquals(expected.skipNotification, spec.skipNotification)
        assertEquals(expected.silenceCall, spec.silenceCall)
    }

    @Test
    fun `allow returns fully permissive response`() {
        assertSpec(
            spec = CallResponseSpec.allow(),
            expected = ExpectedResponse(
                disallowCall = false,
                rejectCall = false,
                skipCallLog = false,
                skipNotification = false,
                silenceCall = false
            )
        )
    }

    @Test
    fun `reject returns expected flags for each blocking mode`() {
        val expectedByMode = mapOf(
            BlockingAction.SILENT to ExpectedResponse(true, false, true, true, false),
            BlockingAction.NOTIFY to ExpectedResponse(true, false, true, true, false),
            BlockingAction.VOICEMAIL to ExpectedResponse(true, true, true, false, false)
        )

        expectedByMode.forEach { (mode, expectedResponse) ->
            assertSpec(
                spec = CallResponseSpec.reject(mode),
                expected = expectedResponse
            )
        }
    }

    @Test
    fun `all reject modes disallow and do not silence call`() {
        BlockingAction.entries.forEach { mode ->
            val spec = CallResponseSpec.reject(mode)
            assertTrue("$mode should disallow call", spec.disallowCall)
            assertFalse("$mode should not silence call", spec.silenceCall)
        }
    }

    @Test
    fun `all reject modes request call log suppression`() {
        BlockingAction.entries.forEach { mode ->
            val spec = CallResponseSpec.reject(mode)
            assertTrue("$mode should request call log suppression", spec.skipCallLog)
        }
    }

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

    @Test
    fun `SILENT and NOTIFY modes skip system notification while VOICEMAIL does not`() {
        BlockingAction.entries.forEach { mode ->
            val spec = CallResponseSpec.reject(mode)
            assertEquals(
                "$mode skipNotification mismatch",
                mode != BlockingAction.VOICEMAIL,
                spec.skipNotification
            )
        }
    }
}
