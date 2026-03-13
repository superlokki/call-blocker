package com.example.callblocker.service

import com.example.callblocker.data.BlockedCallDao
import com.example.callblocker.data.BlockingAction
import com.example.callblocker.data.ScreeningSettings
import com.example.callblocker.data.SettingsRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class CallScreenerTest {

    private val settings: SettingsRepository = mockk()
    private val dao: BlockedCallDao = mockk()
    private lateinit var screener: CallScreener

    /** Helper: mock screeningSettings with given overrides from defaults. */
    private fun mockSettings(
        isBlockingEnabled: Boolean = true,
        blockingMode: BlockingAction = BlockingAction.NOTIFY,
        allowVerifiedCalls: Boolean = false,
        allowIdentifiedCalls: Boolean = false
    ) {
        every { settings.screeningSettings } returns flowOf(
            ScreeningSettings(
                isBlockingEnabled = isBlockingEnabled,
                blockingMode = blockingMode,
                allowVerifiedCalls = allowVerifiedCalls,
                allowIdentifiedCalls = allowIdentifiedCalls
            )
        )
    }

    @Before
    fun setUp() {
        screener = CallScreener(settings, dao)
    }

    // --- Core decision logic ---

    @Test
    fun `blocking disabled allows any call`() = runTest {
        mockSettings(isBlockingEnabled = false)

        val result = screener.evaluate(CallMetadata(isContact = false))

        assertTrue(result is ScreeningDecision.Allow)
    }

    @Test
    fun `blocking enabled but caller is contact allows call`() = runTest {
        mockSettings()

        val result = screener.evaluate(CallMetadata(isContact = true))

        assertTrue(result is ScreeningDecision.Allow)
    }

    @Test
    fun `blocking enabled and caller is not contact blocks call`() = runTest {
        mockSettings(blockingMode = BlockingAction.NOTIFY)

        val result = screener.evaluate(CallMetadata(isContact = false))

        assertTrue(result is ScreeningDecision.Block)
        assertEquals(BlockingAction.NOTIFY, (result as ScreeningDecision.Block).action)
    }

    @Test
    fun `blocked call uses configured mode`() = runTest {
        BlockingAction.entries.forEach { mode ->
            mockSettings(blockingMode = mode)

            val result = screener.evaluate(CallMetadata(isContact = false))

            assertTrue(result is ScreeningDecision.Block)
            assertEquals(mode, (result as ScreeningDecision.Block).action)
        }
    }

    // --- STIR/SHAKEN verification ---

    @Test
    fun `verified call allowed when setting enabled`() = runTest {
        mockSettings(allowVerifiedCalls = true)

        val result = screener.evaluate(
            CallMetadata(
                isContact = false,
                verificationStatus = VerificationStatus.PASSED
            )
        )

        assertTrue(result is ScreeningDecision.Allow)
    }

    @Test
    fun `verified call blocked when setting disabled`() = runTest {
        mockSettings(allowVerifiedCalls = false)

        val result = screener.evaluate(
            CallMetadata(
                isContact = false,
                verificationStatus = VerificationStatus.PASSED
            )
        )

        assertTrue(result is ScreeningDecision.Block)
    }

    @Test
    fun `failed verification blocks call even when setting enabled`() = runTest {
        mockSettings(allowVerifiedCalls = true, blockingMode = BlockingAction.SILENT)

        val result = screener.evaluate(
            CallMetadata(
                isContact = false,
                verificationStatus = VerificationStatus.FAILED
            )
        )

        assertTrue(result is ScreeningDecision.Block)
    }

    @Test
    fun `not verified status blocks call even when setting enabled`() = runTest {
        mockSettings(allowVerifiedCalls = true)

        val result = screener.evaluate(
            CallMetadata(
                isContact = false,
                verificationStatus = VerificationStatus.NOT_VERIFIED
            )
        )

        assertTrue(result is ScreeningDecision.Block)
    }

    // --- Caller ID (CNAM) ---

    @Test
    fun `identified call allowed when setting enabled`() = runTest {
        mockSettings(allowIdentifiedCalls = true)

        val result = screener.evaluate(
            CallMetadata(
                isContact = false,
                callerDisplayName = "Jean Dupont"
            )
        )

        assertTrue(result is ScreeningDecision.Allow)
    }

    @Test
    fun `identified call blocked when setting disabled`() = runTest {
        mockSettings(allowIdentifiedCalls = false)

        val result = screener.evaluate(
            CallMetadata(
                isContact = false,
                callerDisplayName = "Jean Dupont"
            )
        )

        assertTrue(result is ScreeningDecision.Block)
    }

    @Test
    fun `null caller name blocks call even when setting enabled`() = runTest {
        mockSettings(allowIdentifiedCalls = true)

        val result = screener.evaluate(
            CallMetadata(
                isContact = false,
                callerDisplayName = null
            )
        )

        assertTrue(result is ScreeningDecision.Block)
    }

    @Test
    fun `blank caller name blocks call even when setting enabled`() = runTest {
        mockSettings(allowIdentifiedCalls = true)

        val result = screener.evaluate(
            CallMetadata(
                isContact = false,
                callerDisplayName = "   "
            )
        )

        assertTrue(result is ScreeningDecision.Block)
    }

    @Test
    fun `empty string caller name blocks call even when setting enabled`() = runTest {
        mockSettings(allowIdentifiedCalls = true)

        val result = screener.evaluate(
            CallMetadata(
                isContact = false,
                callerDisplayName = ""
            )
        )

        assertTrue(result is ScreeningDecision.Block)
    }

    // --- Priority and combinations ---

    @Test
    fun `contact takes priority over verification status`() = runTest {
        mockSettings()

        val result = screener.evaluate(
            CallMetadata(
                isContact = true,
                verificationStatus = VerificationStatus.FAILED
            )
        )

        assertTrue(result is ScreeningDecision.Allow)
    }

    @Test
    fun `contact takes priority over caller display name`() = runTest {
        mockSettings(allowIdentifiedCalls = false)

        val result = screener.evaluate(
            CallMetadata(
                isContact = true,
                callerDisplayName = null
            )
        )

        assertTrue(result is ScreeningDecision.Allow)
    }

    @Test
    fun `both trust signals enabled and call matches both allows call`() = runTest {
        mockSettings(allowVerifiedCalls = true, allowIdentifiedCalls = true)

        val result = screener.evaluate(
            CallMetadata(
                isContact = false,
                verificationStatus = VerificationStatus.PASSED,
                callerDisplayName = "SFR Service Client"
            )
        )

        assertTrue(result is ScreeningDecision.Allow)
    }

    @Test
    fun `failed verification with caller ID allowed when identified setting enabled`() = runTest {
        mockSettings(allowVerifiedCalls = true, allowIdentifiedCalls = true)

        val result = screener.evaluate(
            CallMetadata(
                isContact = false,
                verificationStatus = VerificationStatus.FAILED,
                callerDisplayName = "Restaurant Le Petit"
            )
        )

        assertTrue(result is ScreeningDecision.Allow)
    }

    @Test
    fun `default metadata values block when trust settings enabled`() = runTest {
        mockSettings(allowVerifiedCalls = true, allowIdentifiedCalls = true)

        val result = screener.evaluate(CallMetadata(isContact = false))

        assertTrue(result is ScreeningDecision.Block)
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
            assertTrue("Should have thrown", false)
        } catch (e: RuntimeException) {
            assertEquals("DB full", e.message)
        }
    }
}
