package com.example.callblocker.service

import com.example.callblocker.data.BlockedCall
import com.example.callblocker.data.BlockedCallDao
import com.example.callblocker.data.BlockingAction
import com.example.callblocker.data.ScreeningSettings
import kotlinx.coroutines.flow.StateFlow

enum class VerificationStatus {

    NOT_VERIFIED,

    PASSED,

    FAILED;

    companion object {

        fun fromConnectionStatus(

            status: Int
        ): VerificationStatus = when (status) {
            android.telecom.Connection.VERIFICATION_STATUS_PASSED -> PASSED
            android.telecom.Connection.VERIFICATION_STATUS_FAILED -> FAILED
            else -> NOT_VERIFIED
        }
    }
}


data class CallMetadata(

    val isContact: Boolean,

    val verificationStatus: VerificationStatus = VerificationStatus.NOT_VERIFIED,

    val callerDisplayName: String? = null
)

/**
 * Screening decision: either [Allow] (let the call through) or [Block] with a specific action.
 * Using a sealed class makes illegal states unrepresentable — there is no way to have
 * a "not blocked" result carrying a blocking action.
 */
sealed class ScreeningDecision {
    data object Allow : ScreeningDecision()

    data class Block(

        val action: BlockingAction
    ) : ScreeningDecision()
}

class CallScreener(

    private val settings: StateFlow<ScreeningSettings>,

    private val dao: BlockedCallDao
) {
    /** Whether call blocking is currently enabled. Reads from in-memory [StateFlow]. */
    val isBlockingEnabled: Boolean get() = settings.value.isBlockingEnabled

    /**
     * Evaluates whether an incoming call should be blocked.
     * This method itself performs no I/O — it reads from an in-memory [StateFlow].
     *
     * Evaluation priority (first match wins):
     * 1. Blocking disabled → allow
     * 2. Caller is a contact → allow
     * 3. STIR/SHAKEN verified (if setting enabled) → allow
     * 4. Caller ID present (if setting enabled) → allow
     * 5. Otherwise, → block with configured mode
     */
    fun evaluate(

        metadata: CallMetadata
    ): ScreeningDecision {
        val s = settings.value

        if (!s.isBlockingEnabled) return ScreeningDecision.Allow
        if (metadata.isContact) return ScreeningDecision.Allow

        if (s.allowVerifiedCalls && metadata.verificationStatus == VerificationStatus.PASSED) {
            return ScreeningDecision.Allow
        }

        if (s.allowIdentifiedCalls && !metadata.callerDisplayName.isNullOrBlank()) {
            return ScreeningDecision.Allow
        }

        return ScreeningDecision.Block(action = s.blockingMode)
    }

    /** Persists a blocked call record to the Room database. */
    suspend fun logBlockedCall(

        number: String,

        decision: ScreeningDecision.Block
    ) {
        dao.insert(
            BlockedCall(
                number = number,
                timestamp = System.currentTimeMillis(),
                action = decision.action
            )
        )
    }
}
