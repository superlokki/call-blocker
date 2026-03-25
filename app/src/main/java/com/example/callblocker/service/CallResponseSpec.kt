package com.example.callblocker.service

import com.example.callblocker.data.BlockingAction

/**
 * Abstracts the Android `CallScreeningService.CallResponse` flags into a testable data class.
 *
 * Flag semantics (Android CallScreeningService API):
 * - `disallowCall`: prevents the call from ringing on the device
 * - `rejectCall`: true = actively reject/disconnect the call;
 *   false with disallowCall=true = silently decline (typically routes to voicemail).
 *   Note: actual voicemail routing behavior varies by OEM and carrier.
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
        private val ALLOW = CallResponseSpec(
            disallowCall = false,
            rejectCall = false,
            skipCallLog = false,
            skipNotification = false,
            silenceCall = false
        )

        fun allow() = ALLOW

        fun reject(mode: BlockingAction) = CallResponseSpec(
            disallowCall = true,
            // rejectCall=false with disallowCall=true routes to voicemail;
            // rejectCall=true actively disconnects the call.
            rejectCall = mode != BlockingAction.VOICEMAIL,
            skipCallLog = true,
            // Only SILENT suppresses the system "missed call" notification.
            // NOTIFY keeps it (user also gets our custom notification).
            // VOICEMAIL keeps it (voicemail routing implies a missed call).
            skipNotification = mode == BlockingAction.SILENT,
            silenceCall = true
        )
    }
}
