package com.example.callblocker.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.pm.PackageManager
import android.os.Bundle
import android.telecom.Call
import android.telecom.CallScreeningService
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.callblocker.BuildConfig
import com.example.callblocker.R
import com.example.callblocker.data.AppDatabase
import com.example.callblocker.data.BlockingAction
import com.example.callblocker.data.ScreeningSettings
import com.example.callblocker.data.SettingsRepository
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
import java.util.concurrent.atomic.AtomicInteger

class CallBlockerService : CallScreeningService() {

    companion object {
        private const val TAG = "CallBlocker"
        private const val CHANNEL_ID = "blocked_calls"
        // Android kills the screening service if it does not respond within ~5s.
        // We use 4.5s to leave margin. Any failure defaults to allowing the call —
        // blocking a legitimate call is worse than missing a spam call.
        private const val PROCESS_TIMEOUT_MS = 4500L
        private val notificationId = AtomicInteger(0)
    }

    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        Log.e(TAG, "Unhandled exception in CallBlockerService", throwable)
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO + exceptionHandler)
    private lateinit var screener: CallScreener
    private val notificationManager by lazy { getSystemService(NotificationManager::class.java) }

    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "CallBlockerService created")
        try {
            val settings = SettingsRepository(applicationContext)
            val cachedSettings = settings.screeningSettings
                .stateIn(scope, SharingStarted.Eagerly, ScreeningSettings())
            val dao = AppDatabase.getInstance(applicationContext).blockedCallDao()
            screener = CallScreener(cachedSettings, dao)
            createNotificationChannel()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize CallBlockerService — calls will be allowed through", e)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
        Log.d(TAG, "CallBlockerService destroyed")
    }

    override fun onScreenCall(callDetails: Call.Details) {
        Log.d(TAG, "onScreenCall - incoming call")

        // If initialization failed, allow the call through (fail-open)
        if (!::screener.isInitialized) {
            Log.e(TAG, "Screener not initialized, allowing call through")
            respondToCall(callDetails, CallResponseSpec.allow().toCallResponse())
            return
        }

        scope.launch {
            val response = try {
                withTimeoutOrNull(PROCESS_TIMEOUT_MS) {
                    processCall(callDetails)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to process call: ${e.message}", e)
                null
            } ?: CallResponseSpec.allow().toCallResponse()

            respondToCall(callDetails, response)
        }
    }

    private fun dumpCallDetails(callDetails: Call.Details) {
        Log.d(TAG, "===== Call.Details dump =====")
        Log.d(TAG, "handle: ${callDetails.handle}")
        Log.d(TAG, "handle.schemeSpecificPart: ${callDetails.handle?.schemeSpecificPart}")
        Log.d(TAG, "callerDisplayName: '${callDetails.callerDisplayName}'")
        Log.d(TAG, "callerNumberVerificationStatus: ${callDetails.callerNumberVerificationStatus}")
        Log.d(TAG, "callDirection: ${callDetails.callDirection}")
        Log.d(TAG, "accountHandle: ${callDetails.accountHandle}")
        Log.d(TAG, "callProperties: ${callDetails.callProperties}")
        Log.d(TAG, "callCapabilities: ${callDetails.callCapabilities}")
        Log.d(TAG, "creationTimeMillis: ${callDetails.creationTimeMillis}")
        logBundle("extras", callDetails.extras)
        logBundle("intentExtras", callDetails.intentExtras)
        Log.d(TAG, "===== End Call.Details dump =====")
    }

    @Suppress("DEPRECATION") // Bundle.get() is the only way to dump unknown-typed extras
    private fun logBundle(label: String, bundle: Bundle?) {
        if (bundle != null && !bundle.isEmpty) {
            for (key in bundle.keySet()) Log.d(TAG, "$label[$key]: ${bundle.get(key)}")
        } else {
            Log.d(TAG, "$label: (empty)")
        }
    }

    private suspend fun processCall(callDetails: Call.Details): CallResponse {
        if (BuildConfig.DEBUG) dumpCallDetails(callDetails)

        // Fast path: skip contacts query when blocking is disabled
        if (!screener.settings.value.isBlockingEnabled) {
            Log.d(TAG, "Blocking disabled, allowing call without contacts query")
            return CallResponseSpec.allow().toCallResponse()
        }

        val number = callDetails.handle?.schemeSpecificPart
        val metadata = CallMetadata(
            isContact = ContactsHelper.isContact(applicationContext, number),
            verificationStatus = VerificationStatus.fromConnectionStatus(
                callDetails.callerNumberVerificationStatus
            ),
            callerDisplayName = callDetails.callerDisplayName
        )
        Log.d(TAG, "Evaluation — isContact: ${metadata.isContact}, verification: ${metadata.verificationStatus}, hasDisplayName: ${!metadata.callerDisplayName.isNullOrBlank()}")

        return when (val decision = screener.evaluate(metadata)) {
            is ScreeningDecision.Allow -> {
                Log.d(TAG, "Screening result — allow")
                CallResponseSpec.allow().toCallResponse()
            }
            is ScreeningDecision.Block -> {
                Log.d(TAG, "Screening result — block with action: ${decision.action}")

                try {
                    screener.logBlockedCall(
                        number ?: getString(R.string.unknown_number_short),
                        decision.action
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
            CHANNEL_ID, getString(R.string.notification_channel_name), NotificationManager.IMPORTANCE_DEFAULT
        )
        channel.lockscreenVisibility = Notification.VISIBILITY_PRIVATE
        manager.createNotificationChannel(channel)
    }

    private fun showNotification(number: String) {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            Log.w(TAG, "POST_NOTIFICATIONS not granted, skipping notification")
            return
        }
        val manager = notificationManager ?: run {
            Log.e(TAG, "NotificationManager unavailable, cannot show notification")
            return
        }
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
        manager.notify(notificationId.incrementAndGet(), notification)
    }
}
