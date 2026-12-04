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
 * - `skipCallLog`: asks Telecom not to surface the blocked call in the user-visible call log.
 *   Android documents this as a carrier/system-only flag, so third-party apps should treat it
 *   as a best-effort request rather than a guarantee.
 * - `skipNotification`: suppress the system "missed call" notification
 * - `silenceCall`: mute the ringtone for calls which are allowed to continue ringing.
 *
 * Only [allow] and [reject] produce valid configurations; the constructor is private
 * to prevent inconsistent flag combinations.
 */
@ConsistentCopyVisibility
data class CallResponseSpec private constructor(
    val disallowCall : Boolean ,
    val rejectCall : Boolean ,
    val skipCallLog : Boolean ,
    val skipNotification : Boolean ,
    val silenceCall : Boolean
) {
    companion object {
        private val ALLOW = CallResponseSpec(
            disallowCall = false ,
            rejectCall = false ,
            skipCallLog = false ,
            skipNotification = false ,
            silenceCall = false
        )

        fun allow() : CallResponseSpec = ALLOW

        fun reject(mode : BlockingAction) : CallResponseSpec = CallResponseSpec(
            disallowCall = true ,
            // VOICEMAIL: rejectCall=true actively disconnects,
            // carrier routes to voicemail immediately.
            // SILENT/NOTIFY: rejectCall=false silently declines on device,
            // caller still hears ringing,
            // but the phone never rings locally.
            rejectCall = mode == BlockingAction.VOICEMAIL ,
            skipCallLog = true ,
            // SILENT: suppress all notifications.
            // NOTIFY: suppress the system "missed call" notification so the user does not
            // receive a duplicate alongside Call Blocker's own notification.
            // VOICEMAIL: let system/voicemail notifications behave normally.
            skipNotification = mode != BlockingAction.VOICEMAIL ,
            silenceCall = false
        )
    }
}
