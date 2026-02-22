package com.example.callblocker.service

import com.example.callblocker.data.BlockedCall
import com.example.callblocker.data.BlockedCallDao
import com.example.callblocker.data.BlockingAction
import com.example.callblocker.data.SettingsRepository
import kotlinx.coroutines.flow.first

enum class VerificationStatus {
    NOT_VERIFIED, PASSED, FAILED;

    companion object {
        fun fromConnectionStatus(status: Int): VerificationStatus = when (status) {
            1 -> PASSED  // Connection.VERIFICATION_STATUS_PASSED
            2 -> FAILED  // Connection.VERIFICATION_STATUS_FAILED
            else -> NOT_VERIFIED
        }
    }
}

data class CallMetadata(
    val isContact: Boolean,
    val verificationStatus: VerificationStatus = VerificationStatus.NOT_VERIFIED,
    val callerDisplayName: String? = null
)

data class ScreeningResult(
    val shouldBlock: Boolean,
    val action: BlockingAction = BlockingAction.NOTIFY
)

class CallScreener(
    private val settings: SettingsRepository,
    private val dao: BlockedCallDao
) {
    suspend fun evaluate(metadata: CallMetadata): ScreeningResult {
        val enabled = settings.isBlockingEnabled.first()
        if (!enabled) return ScreeningResult(shouldBlock = false)
        if (metadata.isContact) return ScreeningResult(shouldBlock = false)

        val allowVerified = settings.allowVerifiedCalls.first()
        if (allowVerified && metadata.verificationStatus == VerificationStatus.PASSED) {
            return ScreeningResult(shouldBlock = false)
        }

        val allowIdentified = settings.allowIdentifiedCalls.first()
        if (allowIdentified && !metadata.callerDisplayName.isNullOrBlank()) {
            return ScreeningResult(shouldBlock = false)
        }

        val mode = settings.blockingMode.first()
        return ScreeningResult(shouldBlock = true, action = mode)
    }

    suspend fun logBlockedCall(number: String, action: BlockingAction) {
        dao.insert(
            BlockedCall(
                number = number,
                timestamp = System.currentTimeMillis(),
                action = action
            )
        )
    }
}
