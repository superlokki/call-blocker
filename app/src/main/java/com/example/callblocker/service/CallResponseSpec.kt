package com.example.callblocker.service

import com.example.callblocker.data.BlockingAction

/**
 * Abstracts the Android `CallScreeningService.CallResponse` flags into a testable data class.
 *
 * Flag semantics (Android CallScreeningService API):
 * - `disallowCall`: prevents the call from ringing on the device
 * - `rejectCall`: true = route to voicemail, false = disconnect immediately
 * - `skipCallLog`: omit the call from the system call log
 * - `skipNotification`: suppress the system "missed call" notification
 * - `silenceCall`: mute the ringtone (belt-and-suspenders with disallowCall)
 *
 * Only [allow] and [reject] produce valid configurations; the constructor is private
 * to prevent inconsistent flag combinations.
 */
@ConsistentCopyVisibility
data class CallResponseSpec private constructor(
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
            skipCallLog = true,
            skipNotification = mode == BlockingAction.SILENT,
            silenceCall = true
        )
    }
}
