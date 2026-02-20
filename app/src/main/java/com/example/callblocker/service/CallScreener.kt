package com.example.callblocker.service

import com.example.callblocker.data.BlockedCall
import com.example.callblocker.data.BlockedCallDao
import com.example.callblocker.data.BlockingAction
import com.example.callblocker.data.SettingsRepository
import kotlinx.coroutines.flow.first

data class ScreeningResult(
    val shouldBlock: Boolean,
    val action: BlockingAction = BlockingAction.NOTIFY
)

class CallScreener(
    private val settings: SettingsRepository,
    private val dao: BlockedCallDao
) {
    suspend fun evaluate(isContact: Boolean): ScreeningResult {
        val enabled = settings.isBlockingEnabled.first()
        if (!enabled) return ScreeningResult(shouldBlock = false)
        if (isContact) return ScreeningResult(shouldBlock = false)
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
