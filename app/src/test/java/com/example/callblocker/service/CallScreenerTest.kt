package com.example.callblocker.service

import com.example.callblocker.data.BlockedCallDao
import com.example.callblocker.data.BlockingAction
import com.example.callblocker.data.SettingsRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class CallScreenerTest {

    private val settings: SettingsRepository = mockk()
    private val dao: BlockedCallDao = mockk()
    private lateinit var screener: CallScreener

    @Before
    fun setUp() {
        screener = CallScreener(settings, dao)
    }

    // --- Core decision logic ---

    @Test
    fun `blocking disabled allows any call`() = runTest {
        every { settings.isBlockingEnabled } returns flowOf(false)

        val result = screener.evaluate(isContact = false)

        assertFalse(result.shouldBlock)
    }

    @Test
    fun `blocking enabled but caller is contact allows call`() = runTest {
        every { settings.isBlockingEnabled } returns flowOf(true)

        val result = screener.evaluate(isContact = true)

        assertFalse(result.shouldBlock)
    }

    @Test
    fun `blocking enabled and caller is not contact blocks call`() = runTest {
        every { settings.isBlockingEnabled } returns flowOf(true)
        every { settings.blockingMode } returns flowOf(BlockingAction.NOTIFY)

        val result = screener.evaluate(isContact = false)

        assertTrue(result.shouldBlock)
        assertEquals(BlockingAction.NOTIFY, result.action)
    }

    @Test
    fun `blocked call uses configured mode`() = runTest {
        every { settings.isBlockingEnabled } returns flowOf(true)

        BlockingAction.entries.forEach { mode ->
            every { settings.blockingMode } returns flowOf(mode)

            val result = screener.evaluate(isContact = false)

            assertTrue(result.shouldBlock)
            assertEquals(mode, result.action)
        }
    }

    // --- Database logging ---

    @Test
    fun `logBlockedCall inserts with correct number and action`() = runTest {
        coEvery { dao.insert(any()) } returns Unit

        screener.logBlockedCall("+33612345678", BlockingAction.SILENT)

        coVerify {
            dao.insert(match {
                it.number == "+33612345678" && it.action == BlockingAction.SILENT
            })
        }
    }

    @Test
    fun `logBlockedCall sets timestamp to current time`() = runTest {
        coEvery { dao.insert(any()) } returns Unit
        val before = System.currentTimeMillis()

        screener.logBlockedCall("+33600000000", BlockingAction.NOTIFY)

        val after = System.currentTimeMillis()
        coVerify {
            dao.insert(match { it.timestamp in before..after })
        }
    }

    @Test
    fun `logBlockedCall propagates database exception`() = runTest {
        coEvery { dao.insert(any()) } throws RuntimeException("DB full")

        try {
            screener.logBlockedCall("+33600000000", BlockingAction.VOICEMAIL)
            assertFalse("Should have thrown", true)
        } catch (e: RuntimeException) {
            assertEquals("DB full", e.message)
        }
    }
}
