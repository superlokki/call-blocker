package com.example.callblocker.service

import com.example.callblocker.data.BlockingAction

data class CallResponseSpec(
    val disallowCall: Boolean,
    val rejectCall: Boolean,
    val skipCallLog: Boolean,
    val skipNotification: Boolean,
    val silenceCall: Boolean
) {
    companion object {
        fun allow() = CallResponseSpec(
            disallowCall = false,
            rejectCall = false,
            skipCallLog = false,
            skipNotification = false,
            silenceCall = false
        )

        fun reject(mode: BlockingAction) = CallResponseSpec(
            disallowCall = true,
            rejectCall = mode == BlockingAction.VOICEMAIL,
            skipCallLog = false,
            skipNotification = mode == BlockingAction.SILENT,
            silenceCall = true
        )
    }
}
