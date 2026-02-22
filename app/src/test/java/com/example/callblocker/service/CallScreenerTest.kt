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
        every { settings.allowVerifiedCalls } returns flowOf(false)
        every { settings.allowIdentifiedCalls } returns flowOf(false)
    }

    // --- Core decision logic ---

    @Test
    fun `blocking disabled allows any call`() = runTest {
        every { settings.isBlockingEnabled } returns flowOf(false)

        val result = screener.evaluate(CallMetadata(isContact = false))

        assertFalse(result.shouldBlock)
    }

    @Test
    fun `blocking enabled but caller is contact allows call`() = runTest {
        every { settings.isBlockingEnabled } returns flowOf(true)

        val result = screener.evaluate(CallMetadata(isContact = true))

        assertFalse(result.shouldBlock)
    }

    @Test
    fun `blocking enabled and caller is not contact blocks call`() = runTest {
        every { settings.isBlockingEnabled } returns flowOf(true)
        every { settings.blockingMode } returns flowOf(BlockingAction.NOTIFY)

        val result = screener.evaluate(CallMetadata(isContact = false))

        assertTrue(result.shouldBlock)
        assertEquals(BlockingAction.NOTIFY, result.action)
    }

    @Test
    fun `blocked call uses configured mode`() = runTest {
        every { settings.isBlockingEnabled } returns flowOf(true)

        BlockingAction.entries.forEach { mode ->
            every { settings.blockingMode } returns flowOf(mode)

            val result = screener.evaluate(CallMetadata(isContact = false))

            assertTrue(result.shouldBlock)
            assertEquals(mode, result.action)
        }
    }

    // --- STIR/SHAKEN verification ---

    @Test
    fun `verified call allowed when setting enabled`() = runTest {
        every { settings.isBlockingEnabled } returns flowOf(true)
        every { settings.allowVerifiedCalls } returns flowOf(true)

        val result = screener.evaluate(
            CallMetadata(
                isContact = false,
                verificationStatus = VerificationStatus.PASSED
            )
        )

        assertFalse(result.shouldBlock)
    }

    @Test
    fun `verified call blocked when setting disabled`() = runTest {
        every { settings.isBlockingEnabled } returns flowOf(true)
        every { settings.allowVerifiedCalls } returns flowOf(false)
        every { settings.blockingMode } returns flowOf(BlockingAction.NOTIFY)

        val result = screener.evaluate(
            CallMetadata(
                isContact = false,
                verificationStatus = VerificationStatus.PASSED
            )
        )

        assertTrue(result.shouldBlock)
    }

    @Test
    fun `failed verification blocks call even when setting enabled`() = runTest {
        every { settings.isBlockingEnabled } returns flowOf(true)
        every { settings.allowVerifiedCalls } returns flowOf(true)
        every { settings.blockingMode } returns flowOf(BlockingAction.SILENT)

        val result = screener.evaluate(
            CallMetadata(
                isContact = false,
                verificationStatus = VerificationStatus.FAILED
            )
        )

        assertTrue(result.shouldBlock)
    }

    @Test
    fun `not verified status blocks call even when setting enabled`() = runTest {
        every { settings.isBlockingEnabled } returns flowOf(true)
        every { settings.allowVerifiedCalls } returns flowOf(true)
        every { settings.blockingMode } returns flowOf(BlockingAction.NOTIFY)

        val result = screener.evaluate(
            CallMetadata(
                isContact = false,
                verificationStatus = VerificationStatus.NOT_VERIFIED
            )
        )

        assertTrue(result.shouldBlock)
    }

    // --- Caller ID (CNAM) ---

    @Test
    fun `identified call allowed when setting enabled`() = runTest {
        every { settings.isBlockingEnabled } returns flowOf(true)
        every { settings.allowIdentifiedCalls } returns flowOf(true)

        val result = screener.evaluate(
            CallMetadata(
                isContact = false,
                callerDisplayName = "Jean Dupont"
            )
        )

        assertFalse(result.shouldBlock)
    }

    @Test
    fun `identified call blocked when setting disabled`() = runTest {
        every { settings.isBlockingEnabled } returns flowOf(true)
        every { settings.allowIdentifiedCalls } returns flowOf(false)
        every { settings.blockingMode } returns flowOf(BlockingAction.NOTIFY)

        val result = screener.evaluate(
            CallMetadata(
                isContact = false,
                callerDisplayName = "Jean Dupont"
            )
        )

        assertTrue(result.shouldBlock)
    }

    @Test
    fun `null caller name blocks call even when setting enabled`() = runTest {
        every { settings.isBlockingEnabled } returns flowOf(true)
        every { settings.allowIdentifiedCalls } returns flowOf(true)
        every { settings.blockingMode } returns flowOf(BlockingAction.NOTIFY)

        val result = screener.evaluate(
            CallMetadata(
                isContact = false,
                callerDisplayName = null
            )
        )

        assertTrue(result.shouldBlock)
    }

    @Test
    fun `blank caller name blocks call even when setting enabled`() = runTest {
        every { settings.isBlockingEnabled } returns flowOf(true)
        every { settings.allowIdentifiedCalls } returns flowOf(true)
        every { settings.blockingMode } returns flowOf(BlockingAction.NOTIFY)

        val result = screener.evaluate(
            CallMetadata(
                isContact = false,
                callerDisplayName = "   "
            )
        )

        assertTrue(result.shouldBlock)
    }

    @Test
    fun `empty string caller name blocks call even when setting enabled`() = runTest {
        every { settings.isBlockingEnabled } returns flowOf(true)
        every { settings.allowIdentifiedCalls } returns flowOf(true)
        every { settings.blockingMode } returns flowOf(BlockingAction.NOTIFY)

        val result = screener.evaluate(
            CallMetadata(
                isContact = false,
                callerDisplayName = ""
            )
        )

        assertTrue(result.shouldBlock)
    }

    // --- Priority and combinations ---

    @Test
    fun `contact takes priority over verification status`() = runTest {
        every { settings.isBlockingEnabled } returns flowOf(true)

        val result = screener.evaluate(
            CallMetadata(
                isContact = true,
                verificationStatus = VerificationStatus.FAILED
            )
        )

        assertFalse(result.shouldBlock)
    }

    @Test
    fun `contact takes priority over caller display name`() = runTest {
        every { settings.isBlockingEnabled } returns flowOf(true)
        every { settings.allowIdentifiedCalls } returns flowOf(false)

        val result = screener.evaluate(
            CallMetadata(
                isContact = true,
                callerDisplayName = null
            )
        )

        assertFalse(result.shouldBlock)
    }

    @Test
    fun `both trust signals enabled and call matches both allows call`() = runTest {
        every { settings.isBlockingEnabled } returns flowOf(true)
        every { settings.allowVerifiedCalls } returns flowOf(true)
        every { settings.allowIdentifiedCalls } returns flowOf(true)

        val result = screener.evaluate(
            CallMetadata(
                isContact = false,
                verificationStatus = VerificationStatus.PASSED,
                callerDisplayName = "SFR Service Client"
            )
        )

        assertFalse(result.shouldBlock)
    }

    @Test
    fun `failed verification with caller ID allowed when identified setting enabled`() = runTest {
        every { settings.isBlockingEnabled } returns flowOf(true)
        every { settings.allowVerifiedCalls } returns flowOf(true)
        every { settings.allowIdentifiedCalls } returns flowOf(true)

        val result = screener.evaluate(
            CallMetadata(
                isContact = false,
                verificationStatus = VerificationStatus.FAILED,
                callerDisplayName = "Restaurant Le Petit"
            )
        )

        assertFalse(result.shouldBlock)
    }

    @Test
    fun `default metadata values block when trust settings enabled`() = runTest {
        every { settings.isBlockingEnabled } returns flowOf(true)
        every { settings.allowVerifiedCalls } returns flowOf(true)
        every { settings.allowIdentifiedCalls } returns flowOf(true)
        every { settings.blockingMode } returns flowOf(BlockingAction.NOTIFY)

        val result = screener.evaluate(CallMetadata(isContact = false))

        assertTrue(result.shouldBlock)
    }

    // --- VerificationStatus.fromConnectionStatus ---

    @Test
    fun `fromConnectionStatus maps PASSED correctly`() {
        assertEquals(VerificationStatus.PASSED, VerificationStatus.fromConnectionStatus(1))
    }

    @Test
    fun `fromConnectionStatus maps FAILED correctly`() {
        assertEquals(VerificationStatus.FAILED, VerificationStatus.fromConnectionStatus(2))
    }

    @Test
    fun `fromConnectionStatus maps NOT_VERIFIED correctly`() {
        assertEquals(VerificationStatus.NOT_VERIFIED, VerificationStatus.fromConnectionStatus(0))
    }

    @Test
    fun `fromConnectionStatus maps unknown values to NOT_VERIFIED`() {
        assertEquals(VerificationStatus.NOT_VERIFIED, VerificationStatus.fromConnectionStatus(-1))
        assertEquals(VerificationStatus.NOT_VERIFIED, VerificationStatus.fromConnectionStatus(99))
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
