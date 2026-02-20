package com.example.callblocker.data

import org.junit.Assert.assertEquals
import org.junit.Test

class BlockedCallTest {
    @Test
    fun `create BlockedCall with all fields`() {
        val call = BlockedCall(
            number = "+33612345678",
            timestamp = 1708300000000L,
            action = BlockingAction.NOTIFY
        )
        assertEquals("+33612345678", call.number)
        assertEquals(1708300000000L, call.timestamp)
        assertEquals(BlockingAction.NOTIFY, call.action)
        assertEquals(0L, call.id)
    }

    @Test
    fun `BlockingAction has three values`() {
        assertEquals(3, BlockingAction.entries.size)
        assertEquals(BlockingAction.SILENT, BlockingAction.valueOf("SILENT"))
        assertEquals(BlockingAction.NOTIFY, BlockingAction.valueOf("NOTIFY"))
        assertEquals(BlockingAction.VOICEMAIL, BlockingAction.valueOf("VOICEMAIL"))
    }
}
