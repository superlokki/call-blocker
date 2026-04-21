package com.example.callblocker.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class BlockedCallTest {

    private fun validBlockedCall(
        id: Long = 0,
        number: String = "+33612345678",
        timestamp: Long = 1708300000000L,
        action: BlockingAction = BlockingAction.NOTIFY
    ) = BlockedCall(
        id = id,
        number = number,
        timestamp = timestamp,
        action = action
    )

    private fun assertConstructorFails(number: String = "+33612345678", timestamp: Long = 1000L) {
        assertThrows(IllegalArgumentException::class.java) {
            BlockedCall(number = number, timestamp = timestamp, action = BlockingAction.NOTIFY)
        }
    }

    @Test
    fun `create BlockedCall with all fields`() {
        val call = validBlockedCall(id = 5)
        assertEquals(5L, call.id)
        assertEquals("+33612345678", call.number)
        assertEquals(1708300000000L, call.timestamp)
        assertEquals(BlockingAction.NOTIFY, call.action)
    }

    @Test
    fun `default id is 0`() {
        val call = validBlockedCall(action = BlockingAction.SILENT)
        assertEquals(0L, call.id)
    }

    @Test
    fun `copy preserves unchanged fields`() {
        val original = validBlockedCall(id = 1)
        val copied = original.copy(action = BlockingAction.VOICEMAIL)
        assertEquals(original.id, copied.id)
        assertEquals(original.number, copied.number)
        assertEquals(original.timestamp, copied.timestamp)
        assertEquals(BlockingAction.VOICEMAIL, copied.action)
    }

    @Test
    fun `equality based on all fields`() {
        val call1 = validBlockedCall(id = 1)
        val call2 = validBlockedCall(id = 1)
        assertEquals(call1, call2)
    }

    @Test
    fun `different action means not equal`() {
        val call1 = validBlockedCall(id = 1)
        val call2 = call1.copy(action = BlockingAction.SILENT)
        assertNotEquals(call1, call2)
    }

    @Test
    fun `BlockingAction has exactly three values`() {
        assertEquals(3, BlockingAction.entries.size)
    }

    @Test
    fun `BlockingAction valueOf works for all valid names`() {
        assertEquals(BlockingAction.SILENT, BlockingAction.valueOf("SILENT"))
        assertEquals(BlockingAction.NOTIFY, BlockingAction.valueOf("NOTIFY"))
        assertEquals(BlockingAction.VOICEMAIL, BlockingAction.valueOf("VOICEMAIL"))
    }

    @Test
    fun `BlockingAction valueOf throws for invalid name`() {
        assertThrows(IllegalArgumentException::class.java) {
            BlockingAction.valueOf("INVALID_MODE")
        }
    }

    @Test
    fun `BlockingAction entries order is SILENT, NOTIFY, VOICEMAIL`() {
        val entries = BlockingAction.entries
        assertEquals(BlockingAction.SILENT, entries[0])
        assertEquals(BlockingAction.NOTIFY, entries[1])
        assertEquals(BlockingAction.VOICEMAIL, entries[2])
    }

    @Test
    fun `blank number throws IllegalArgumentException`() {
        assertConstructorFails(number = "")
    }

    @Test
    fun `whitespace-only number throws IllegalArgumentException`() {
        assertConstructorFails(number = "   ")
    }

    @Test
    fun `zero timestamp throws IllegalArgumentException`() {
        assertConstructorFails(timestamp = 0)
    }

    @Test
    fun `negative timestamp throws IllegalArgumentException`() {
        assertConstructorFails(timestamp = -1)
    }

    @Test
    fun `parseOrDefault null returns NOTIFY`() {
        assertEquals(BlockingAction.NOTIFY, BlockingAction.parseOrDefault(null))
    }

    @Test
    fun `parseOrDefault valid name returns correct value`() {
        BlockingAction.entries.forEach { action ->
            assertEquals(action, BlockingAction.parseOrDefault(action.name))
        }
    }

    @Test
    fun `parseOrDefault unknown string returns NOTIFY`() {
        assertEquals(BlockingAction.NOTIFY, BlockingAction.parseOrDefault("UNKNOWN"))
    }

    @Test
    fun `parseOrDefault empty string returns NOTIFY`() {
        assertEquals(BlockingAction.NOTIFY, BlockingAction.parseOrDefault(""))
    }
}
