package com.example.callblocker.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Bundle
import android.os.RemoteException
import android.telecom.Call
import android.telecom.CallScreeningService
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.callblocker.BuildConfig
import com.example.callblocker.R
import com.example.callblocker.data.AppDatabase
import com.example.callblocker.data.BlockingAction
import com.example.callblocker.data.ScreeningSettings
import com.example.callblocker.data.SettingsRepository
import com.example.callblocker.hasPermission
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class CallBlockerService : CallScreeningService() {

    companion object {
        private const val TAG = "CallBlocker"
        private const val CHANNEL_ID = "blocked_calls"

        // Android kills the screening service if it does not respond within ~5s.
        // We use 4.5s to leave margin. Any failure defaults to allowing the call —
        // blocking a legitimate call is worse than missing a spam call.
        private const val PROCESS_TIMEOUT_MS = 4500L

        // Fixed ID so init failure notifications replace each other on service recreation
        private const val INIT_FAILURE_NOTIFICATION_ID = Int.MAX_VALUE
    }

    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        Log.e(
            TAG,
            "Unhandled exception escaped all inner catch blocks in CallBlockerService",
            throwable
        )
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO + exceptionHandler)
    private var screener: CallScreener? = null
    private val notificationManager by lazy { getSystemService(NotificationManager::class.java) }
    private val allowResponse by lazy { CallResponseSpec.allow().toCallResponse() }

    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.DEBUG) Log.d(TAG, "CallBlockerService created")
        createNotificationChannel()
        try {
            val settings = SettingsRepository(applicationContext)
            val cachedSettings = settings.screeningSettings
                .stateIn(scope, SharingStarted.Eagerly, ScreeningSettings())
            val dao = AppDatabase.getInstance(applicationContext).blockedCallDao()
            screener = CallScreener(cachedSettings, dao)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize CallBlockerService — calls will be allowed through", e)
            showInitFailureNotification()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
        if (BuildConfig.DEBUG) Log.d(TAG, "CallBlockerService destroyed")
    }

    override fun onScreenCall(callDetails: Call.Details) {
        // Only screen incoming calls — outgoing calls must always pass through
        if (callDetails.callDirection != Call.Details.DIRECTION_INCOMING) {
            if (BuildConfig.DEBUG) Log.d(TAG, "onScreenCall - outgoing/unknown direction, allowing")
            respondToCall(callDetails, allowResponse)
            return
        }
        if (BuildConfig.DEBUG) Log.d(TAG, "onScreenCall - incoming call")

        // If initialization failed, allow the call through (fail-open)
        val screener = this.screener
        if (screener == null) {
            Log.e(TAG, "Screener not initialized, allowing call through")
            respondToCall(callDetails, allowResponse)
            return
        }

        scope.launch {
            val response = try {
                withTimeoutOrNull(PROCESS_TIMEOUT_MS) {
                    processCall(callDetails, screener)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to process call: ${e.message}", e)
                null
            } ?: allowResponse

            try {
                respondToCall(callDetails, response)
            } catch (e: RemoteException) {
                Log.e(TAG, "Failed to send call response (binder dead)", e)
            }
        }
    }

    private fun dumpCallDetails(callDetails: Call.Details) {
        if (BuildConfig.DEBUG) {
            Log.d(TAG, "===== Call.Details dump =====")
            Log.d(TAG, "handle: ${callDetails.handle}")
            Log.d(TAG, "handle.schemeSpecificPart: ${callDetails.handle?.schemeSpecificPart}")
            Log.d(TAG, "callerDisplayName: '${callDetails.callerDisplayName}'")
            Log.d(
                TAG,
                "callerNumberVerificationStatus: ${callDetails.callerNumberVerificationStatus}"
            )
            Log.d(TAG, "callDirection: ${callDetails.callDirection}")
            Log.d(TAG, "accountHandle: ${callDetails.accountHandle}")
            Log.d(TAG, "callProperties: ${callDetails.callProperties}")
            Log.d(TAG, "callCapabilities: ${callDetails.callCapabilities}")
            Log.d(TAG, "creationTimeMillis: ${callDetails.creationTimeMillis}")
            logBundle("extras", callDetails.extras)
            logBundle("intentExtras", callDetails.intentExtras)
            Log.d(TAG, "===== End Call.Details dump =====")
        }
    }

    @Suppress("DEPRECATION") // Bundle.get() is the only way to dump unknown-typed extras
    private fun logBundle(label: String, bundle: Bundle?) {
        if (BuildConfig.DEBUG) {
            if (bundle != null && !bundle.isEmpty) {
                for (key in bundle.keySet()) Log.d(TAG, "$label[$key]: ${bundle.get(key)}")
            } else {
                Log.d(TAG, "$label: (empty)")
            }
        }
    }

    private suspend fun processCall(
        callDetails: Call.Details,
        screener: CallScreener
    ): CallResponse {
        if (BuildConfig.DEBUG) dumpCallDetails(callDetails)

        // Fast path: skip contacts query when blocking is disabled
        if (!screener.isBlockingEnabled) {
            if (BuildConfig.DEBUG) Log.d(
                TAG,
                "Blocking disabled, allowing call without contacts query"
            )
            return allowResponse
        }

        val number = callDetails.handle?.schemeSpecificPart
        val metadata = CallMetadata(
            isContact = ContactsHelper.isContact(applicationContext, number),
            verificationStatus = VerificationStatus.fromConnectionStatus(
                callDetails.callerNumberVerificationStatus
            ),
            callerDisplayName = callDetails.callerDisplayName?.takeIf { it.isNotBlank() }
        )
        if (BuildConfig.DEBUG) {
            Log.d(
                TAG,
                "Evaluation — isContact: ${metadata.isContact}, verification: ${metadata.verificationStatus}, hasDisplayName: ${!metadata.callerDisplayName.isNullOrBlank()}"
            )
        }

        return when (val decision = screener.evaluate(metadata)) {
            is ScreeningDecision.Allow -> {
                if (BuildConfig.DEBUG) Log.d(TAG, "Screening result — allow")
                allowResponse
            }

            is ScreeningDecision.Block -> {
                if (BuildConfig.DEBUG) Log.d(
                    TAG,
                    "Screening result — block with action: ${decision.action}"
                )

                try {
                    screener.logBlockedCall(
                        number ?: getString(R.string.unknown_number_short),
                        decision
                    )
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to log blocked call: ${e.message}", e)
                }

                if (decision.action == BlockingAction.NOTIFY) {
                    try {
                        showNotification(number ?: getString(R.string.unknown_number))
                    } catch (e: Exception) {
                        Log.e(TAG, "Failed to show notification: ${e.message}", e)
                    }
                }

                CallResponseSpec.reject(decision.action).toCallResponse()
            }
        }
    }

    private fun CallResponseSpec.toCallResponse(): CallResponse {
        return CallResponse.Builder()
            .setDisallowCall(disallowCall)
            .setRejectCall(rejectCall)
            .setSkipCallLog(skipCallLog)
            .setSkipNotification(skipNotification)
            .setSilenceCall(silenceCall)
            .build()
    }

    private fun createNotificationChannel() {
        val manager = notificationManager ?: run {
            Log.e(TAG, "NotificationManager unavailable, cannot create channel")
            return
        }
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT
        )
        channel.lockscreenVisibility = Notification.VISIBILITY_PRIVATE
        manager.createNotificationChannel(channel)
    }

    private fun notificationManagerIfPermitted(): NotificationManager? {
        if (!hasPermission(Manifest.permission.POST_NOTIFICATIONS)) {
            Log.w(TAG, "POST_NOTIFICATIONS not granted, skipping notification")
            return null
        }
        return notificationManager ?: run {
            Log.e(TAG, "NotificationManager unavailable")
            null
        }
    }

    private fun showNotification(number: String) {
        val manager = notificationManagerIfPermitted() ?: return
        val publicNotification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(getString(R.string.notification_text_public))
            .build()

        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(getString(R.string.notification_text, number))
            .setPublicVersion(publicNotification)
            .setAutoCancel(true)
            .build()
        // Unique per notification, avoids collision across service restarts (unlike AtomicInteger)
        val id = System.nanoTime().toInt().let { if (it == 0) 1 else it }
        manager.notify(id, notification)
    }

    private fun showInitFailureNotification() {
        try {
            val manager = notificationManagerIfPermitted() ?: return
            val notification = NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle(getString(R.string.notification_init_failure_title))
                .setContentText(getString(R.string.notification_init_failure_text))
                .setAutoCancel(true)
                .build()
            manager.notify(INIT_FAILURE_NOTIFICATION_ID, notification)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to show init failure notification", e)
        }
    }
}
