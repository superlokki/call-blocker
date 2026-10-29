package com.example.callblocker.service

import com.example.callblocker.data.BlockedCallDao
import com.example.callblocker.data.BlockingAction
import com.example.callblocker.data.ScreeningSettings
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class CallScreenerTest {

    private val settingsFlow = MutableStateFlow(ScreeningSettings())
    private val dao: BlockedCallDao = mockk()
    private lateinit var screener: CallScreener

    /** Helper: update settings StateFlow with given overrides from defaults. */
    private fun mockSettings(
        isBlockingEnabled: Boolean = true,
        blockingMode: BlockingAction = BlockingAction.NOTIFY,
        allowVerifiedCalls: Boolean = false
    ) {
        settingsFlow.value = ScreeningSettings(
            isBlockingEnabled = isBlockingEnabled,
            blockingMode = blockingMode,
            allowVerifiedCalls = allowVerifiedCalls
        )
    }

    @Before
    fun setUp() {
        screener = CallScreener(settingsFlow, dao)
    }

    private fun assertAllows(metadata: CallMetadata) {
        assertTrue(screener.evaluate(metadata) is ScreeningDecision.Allow)
    }

    private fun assertBlockedWith(expectedAction: BlockingAction, metadata: CallMetadata) {
        val result = screener.evaluate(metadata)
        assertTrue(result is ScreeningDecision.Block)
        assertEquals(expectedAction, (result as ScreeningDecision.Block).action)
    }

    // --- Core decision logic ---

    @Test
    fun `blocking disabled allows any call`(): Unit = runTest {
        mockSettings(isBlockingEnabled = false)
        assertAllows(CallMetadata(isContact = false))
    }

    @Test
    fun `blocking enabled but caller is contact allows call`(): Unit = runTest {
        mockSettings()
        assertAllows(CallMetadata(isContact = true))
    }

    @Test
    fun `blocking enabled and caller is not contact blocks call`(): Unit = runTest {
        mockSettings(blockingMode = BlockingAction.NOTIFY)
        assertBlockedWith(
            expectedAction = BlockingAction.NOTIFY,
            metadata = CallMetadata(isContact = false)
        )
    }

    @Test
    fun `blocked call uses configured mode`(): Unit = runTest {
        BlockingAction.entries.forEach { mode ->
            mockSettings(blockingMode = mode)
            assertBlockedWith(mode, CallMetadata(isContact = false))
        }
    }

    // --- STIR/SHAKEN verification ---

    @Test
    fun `verified call allowed when setting enabled`(): Unit = runTest {
        mockSettings(allowVerifiedCalls = true)
        assertAllows(
            CallMetadata(
                isContact = false,
                verificationStatus = VerificationStatus.PASSED
            )
        )
    }

    @Test
    fun `verified call blocked when setting disabled`(): Unit = runTest {
        mockSettings()
        assertBlockedWith(
            expectedAction = BlockingAction.NOTIFY,
            CallMetadata(
                isContact = false,
                verificationStatus = VerificationStatus.PASSED
            )
        )
    }

    @Test
    fun `failed verification blocks call even when setting enabled`(): Unit = runTest {
        mockSettings(allowVerifiedCalls = true, blockingMode = BlockingAction.SILENT)
        assertBlockedWith(
            expectedAction = BlockingAction.SILENT,
            CallMetadata(
                isContact = false,
                verificationStatus = VerificationStatus.FAILED
            )
        )
    }

    @Test
    fun `not verified status blocks call even when setting enabled`(): Unit = runTest {
        mockSettings(allowVerifiedCalls = true)
        assertBlockedWith(
            expectedAction = BlockingAction.NOTIFY,
            CallMetadata(
                isContact = false,
                verificationStatus = VerificationStatus.NOT_VERIFIED
            )
        )
    }

    // --- Priority and combinations ---

    @Test
    fun `contact takes priority over verification status`(): Unit = runTest {
        mockSettings()
        assertAllows(
            CallMetadata(
                isContact = true,
                verificationStatus = VerificationStatus.FAILED
            )
        )
    }

    @Test
    fun `default metadata values block when trust settings enabled`(): Unit = runTest {
        mockSettings(allowVerifiedCalls = true)
        assertBlockedWith(
            expectedAction = BlockingAction.NOTIFY,
            metadata = CallMetadata(isContact = false)
        )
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
    fun `logBlockedCall inserts with correct number and action`(): Unit = runTest {
        coEvery { dao.insert(any()) } returns Unit

        screener.logBlockedCall("+33612345678", ScreeningDecision.Block(BlockingAction.SILENT))

        coVerify {
            dao.insert(match {
                it.number == "+33612345678" && it.action == BlockingAction.SILENT
            })
        }
    }

    @Test
    fun `logBlockedCall sets timestamp to current time`(): Unit = runTest {
        coEvery { dao.insert(any()) } returns Unit
        val before = System.currentTimeMillis()

        screener.logBlockedCall("+33600000000", ScreeningDecision.Block(BlockingAction.NOTIFY))

        val after = System.currentTimeMillis()
        coVerify {
            dao.insert(match { it.timestamp in before..after })
        }
    }

    @Test
    fun `logBlockedCall propagates database exception`(): Unit = runTest {
        coEvery { dao.insert(any()) } throws RuntimeException("DB full")
        val error = runCatching {
            screener.logBlockedCall(
                "+33600000000",
                ScreeningDecision.Block(BlockingAction.VOICEMAIL)
            )
        }.exceptionOrNull()

        assertTrue(error is RuntimeException)
        assertEquals("DB full", error?.message)
    }
}
