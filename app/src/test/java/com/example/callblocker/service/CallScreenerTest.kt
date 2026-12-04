package com.example.callblocker.service

import com.example.callblocker.data.BlockReason
import com.example.callblocker.data.BlockedCallDao
import com.example.callblocker.data.BlockingAction
import com.example.callblocker.data.FilterMode
import com.example.callblocker.data.ScreeningSettings
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CallScreenerTest {

    private val settingsFlow = MutableStateFlow<ScreeningSettings?>(ScreeningSettings())
    private val dao: BlockedCallDao = mockk()
    private lateinit var screener: CallScreener

    /** Helper: update settings StateFlow with given overrides from defaults. */
    private fun mockSettings(
        isBlockingEnabled: Boolean = true,
        blockingMode: BlockingAction = BlockingAction.NOTIFY,
        allowVerifiedCalls: Boolean = false,
        filterMode: FilterMode = FilterMode.ALL_UNKNOWN
    ) {
        settingsFlow.value = ScreeningSettings(
            isBlockingEnabled = isBlockingEnabled,
            blockingMode = blockingMode,
            allowVerifiedCalls = allowVerifiedCalls,
            filterMode = filterMode
        )
    }

    @Before
    fun setUp() {
        screener = CallScreener(settingsFlow, dao)
    }

    private suspend fun assertAllows(metadata: CallMetadata) {
        assertTrue(screener.evaluate(metadata) is ScreeningDecision.Allow)
    }

    private suspend fun assertBlockedWith(
        expectedAction: BlockingAction,
        metadata: CallMetadata,
        expectedReason: BlockReason = BlockReason.UNKNOWN_CALLER
    ) {
        val result = screener.evaluate(metadata)
        assertTrue("Expected Block, got $result", result is ScreeningDecision.Block)
        val block = result as ScreeningDecision.Block
        assertEquals(expectedAction, block.action)
        assertEquals(expectedReason, block.reason)
    }

    // --- Cold-start race condition fix ---

    @Test
    fun `awaitSettings suspends until persisted settings are emitted`(): Unit = runTest {
        val coldFlow = MutableStateFlow<ScreeningSettings?>(null)
        val coldScreener = CallScreener(coldFlow, dao)

        val deferred = async { coldScreener.awaitSettings() }
        advanceUntilIdle()
        assertFalse("Should wait while settings are still loading", deferred.isCompleted)

        val persisted = ScreeningSettings(
            isBlockingEnabled = false,
            blockingMode = BlockingAction.SILENT,
            filterMode = FilterMode.ARCEP_AND_SUSPECTS
        )
        coldFlow.value = persisted
        assertEquals(persisted, deferred.await())
    }

    // --- Core decision logic ---

    @Test
    fun `blocking disabled allows any call including ARCEP and spoofed`(): Unit = runTest {
        mockSettings(isBlockingEnabled = false)
        assertAllows(
            CallMetadata(
                isContact = false,
                verificationStatus = VerificationStatus.FAILED,
                isArcepTelemarketing = true
            )
        )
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
            metadata = CallMetadata(isContact = false),
            expectedReason = BlockReason.UNKNOWN_CALLER
        )
    }

    @Test
    fun `blocked call uses configured mode`(): Unit = runTest {
        BlockingAction.entries.forEach { mode ->
            mockSettings(blockingMode = mode)
            assertBlockedWith(mode, CallMetadata(isContact = false))
        }
    }

    // --- ARCEP & STIR/SHAKEN priority ---

    @Test
    fun `ARCEP telemarketing call is blocked even when STIR-SHAKEN PASSED and allowVerified enabled`(): Unit =
        runTest {
            mockSettings(
                allowVerifiedCalls = true,
                filterMode = FilterMode.ALL_UNKNOWN,
                blockingMode = BlockingAction.NOTIFY
            )
            assertBlockedWith(
                expectedAction = BlockingAction.NOTIFY,
                metadata = CallMetadata(
                    isContact = false,
                    verificationStatus = VerificationStatus.PASSED,
                    isArcepTelemarketing = true
                ),
                expectedReason = BlockReason.ARCEP_TELEMARKETING
            )
        }

    @Test
    fun `ARCEP_AND_SUSPECTS mode allows normal unknown callers`(): Unit = runTest {
        mockSettings(filterMode = FilterMode.ARCEP_AND_SUSPECTS)
        assertAllows(
            CallMetadata(
                isContact = false,
                verificationStatus = VerificationStatus.NOT_VERIFIED,
                isArcepTelemarketing = false
            )
        )
        assertAllows(
            CallMetadata(
                isContact = false,
                verificationStatus = VerificationStatus.PASSED,
                isArcepTelemarketing = false
            )
        )
    }

    @Test
    fun `ARCEP_AND_SUSPECTS mode blocks ARCEP telemarketing calls`(): Unit = runTest {
        mockSettings(
            filterMode = FilterMode.ARCEP_AND_SUSPECTS,
            blockingMode = BlockingAction.SILENT
        )
        assertBlockedWith(
            expectedAction = BlockingAction.SILENT,
            metadata = CallMetadata(
                isContact = false,
                verificationStatus = VerificationStatus.PASSED,
                isArcepTelemarketing = true
            ),
            expectedReason = BlockReason.ARCEP_TELEMARKETING
        )
    }

    @Test
    fun `ARCEP_AND_SUSPECTS mode blocks spoofed FAILED verification calls`(): Unit = runTest {
        mockSettings(
            filterMode = FilterMode.ARCEP_AND_SUSPECTS,
            blockingMode = BlockingAction.VOICEMAIL
        )
        assertBlockedWith(
            expectedAction = BlockingAction.VOICEMAIL,
            metadata = CallMetadata(
                isContact = false,
                verificationStatus = VerificationStatus.FAILED,
                isArcepTelemarketing = false
            ),
            expectedReason = BlockReason.SPOOFED_NUMBER
        )
    }

    // --- STIR/SHAKEN verification ---

    @Test
    fun `verified non-ARCEP call allowed when setting enabled`(): Unit = runTest {
        mockSettings(allowVerifiedCalls = true)
        assertAllows(
            CallMetadata(
                isContact = false,
                verificationStatus = VerificationStatus.PASSED,
                isArcepTelemarketing = false
            )
        )
    }

    @Test
    fun `verified call blocked when setting disabled`(): Unit = runTest {
        mockSettings()
        assertBlockedWith(
            expectedAction = BlockingAction.NOTIFY,
            metadata = CallMetadata(
                isContact = false,
                verificationStatus = VerificationStatus.PASSED
            ),
            expectedReason = BlockReason.UNKNOWN_CALLER
        )
    }

    @Test
    fun `failed verification blocks call as spoofed even when setting enabled`(): Unit = runTest {
        mockSettings(allowVerifiedCalls = true, blockingMode = BlockingAction.SILENT)
        assertBlockedWith(
            expectedAction = BlockingAction.SILENT,
            metadata = CallMetadata(
                isContact = false,
                verificationStatus = VerificationStatus.FAILED
            ),
            expectedReason = BlockReason.SPOOFED_NUMBER
        )
    }

    @Test
    fun `not verified status blocks call in ALL_UNKNOWN mode even when setting enabled`(): Unit =
        runTest {
            mockSettings(allowVerifiedCalls = true)
            assertBlockedWith(
                expectedAction = BlockingAction.NOTIFY,
                metadata = CallMetadata(
                    isContact = false,
                    verificationStatus = VerificationStatus.NOT_VERIFIED
                ),
                expectedReason = BlockReason.UNKNOWN_CALLER
            )
        }

    // --- Priority and combinations ---

    @Test
    fun `contact takes priority over ARCEP and verification status`(): Unit = runTest {
        mockSettings()
        assertAllows(
            CallMetadata(
                isContact = true,
                verificationStatus = VerificationStatus.FAILED,
                isArcepTelemarketing = true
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
    fun `logBlockedCall inserts with correct number, action, and reason`(): Unit = runTest {
        coEvery { dao.insert(any()) } returns Unit

        screener.logBlockedCall(
            "+33162123456",
            ScreeningDecision.Block(BlockingAction.SILENT, BlockReason.ARCEP_TELEMARKETING)
        )

        coVerify {
            dao.insert(match {
                it.number == "+33162123456" &&
                    it.action == BlockingAction.SILENT &&
                    it.reason == BlockReason.ARCEP_TELEMARKETING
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
