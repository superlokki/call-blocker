package com.example.callblocker.service

import com.example.callblocker.data.BlockReason
import com.example.callblocker.data.BlockedCall
import com.example.callblocker.data.BlockedCallDao
import com.example.callblocker.data.BlockingAction
import com.example.callblocker.data.FilterMode
import com.example.callblocker.data.ScreeningSettings
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first

enum class VerificationStatus {
    NOT_VERIFIED ,
    PASSED ,
    FAILED;

    companion object {
        fun fromConnectionStatus(status : Int) : VerificationStatus = when (status) {
            android.telecom.Connection.VERIFICATION_STATUS_PASSED -> PASSED
            android.telecom.Connection.VERIFICATION_STATUS_FAILED -> FAILED
            else -> NOT_VERIFIED
        }
    }
}

data class CallMetadata(
    val isContact : Boolean ,
    val verificationStatus : VerificationStatus = VerificationStatus.NOT_VERIFIED ,
    val isArcepTelemarketing : Boolean = false
)

/**
 * Screening decision: either [Allow] (let the call through) or [Block] with a specific action
 * and [BlockReason]. Using a sealed class makes illegal states unrepresentable.
 */
sealed class ScreeningDecision {
    data object Allow : ScreeningDecision()

    data class Block(
        val action : BlockingAction ,
        val reason : BlockReason = BlockReason.UNKNOWN_CALLER
    ) : ScreeningDecision()
}

class CallScreener(
    private val settings : StateFlow<ScreeningSettings?> ,
    private val dao : BlockedCallDao
) {
    /**
     * Suspends until DataStore has emitted real persisted settings at least once.
     * Prevents cold-start race conditions where default settings would otherwise be read
     * before disk preferences finish loading.
     */
    suspend fun awaitSettings() : ScreeningSettings = settings.filterNotNull().first()

    /**
     * Evaluates whether an incoming call should be blocked using [currentSettings].
     * Pure and stateless — performs no I/O.
     *
     * Evaluation priority (first match wins):
     * 1. Blocking disabled → allow
     * 2. Caller is a contact → allow
     * 3. ARCEP telemarketing prefix → block (takes priority over STIR/SHAKEN PASSED)
     * 4. STIR/SHAKEN FAILED (spoofing detected) → block
     * 5. Filter mode ARCEP_AND_SUSPECTS → allow remaining unknown callers
     * 6. STIR/SHAKEN PASSED (if allowVerifiedCalls enabled) → allow
     * 7. Otherwise → block as unknown caller
     */
    fun evaluate(
        metadata : CallMetadata ,
        currentSettings : ScreeningSettings
    ) : ScreeningDecision {
        if (! currentSettings.isBlockingEnabled) return ScreeningDecision.Allow
        if (metadata.isContact) return ScreeningDecision.Allow

        if (metadata.isArcepTelemarketing) {
            return ScreeningDecision.Block(
                action = currentSettings.blockingMode ,
                reason = BlockReason.ARCEP_TELEMARKETING
            )
        }

        if (metadata.verificationStatus == VerificationStatus.FAILED) {
            return ScreeningDecision.Block(
                action = currentSettings.blockingMode ,
                reason = BlockReason.SPOOFED_NUMBER
            )
        }

        if (currentSettings.filterMode == FilterMode.ARCEP_AND_SUSPECTS) {
            return ScreeningDecision.Allow
        }

        if (
            currentSettings.allowVerifiedCalls &&
            metadata.verificationStatus == VerificationStatus.PASSED
        ) {
            return ScreeningDecision.Allow
        }

        return ScreeningDecision.Block(
            action = currentSettings.blockingMode ,
            reason = BlockReason.UNKNOWN_CALLER
        )
    }

    /** Convenience overload awaiting persisted settings before evaluating [metadata]. */
    suspend fun evaluate(metadata : CallMetadata) : ScreeningDecision =
        evaluate(metadata , awaitSettings())

    /** Persists a blocked call record to the Room database. */
    suspend fun logBlockedCall(number : String , decision : ScreeningDecision.Block) {
        dao.insert(
            BlockedCall(
                number = number ,
                timestamp = System.currentTimeMillis() ,
                action = decision.action ,
                reason = decision.reason
            )
        )
    }
}
