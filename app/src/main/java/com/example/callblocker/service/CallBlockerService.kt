package com.example.callblocker.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.pm.PackageManager
import android.telecom.Call
import android.telecom.CallScreeningService
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.callblocker.R
import com.example.callblocker.data.AppDatabase
import com.example.callblocker.data.BlockingAction
import com.example.callblocker.data.SettingsRepository
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicInteger

class CallBlockerService : CallScreeningService() {

    companion object {
        private const val TAG = "CallBlocker"
        private const val CHANNEL_ID = "blocked_calls"
        private const val PROCESS_TIMEOUT_MS = 4500L
        private val notificationId = AtomicInteger(0)
    }

    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        Log.e(TAG, "Unhandled exception in CallBlockerService", throwable)
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO + exceptionHandler)
    private lateinit var screener: CallScreener

    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "CallBlockerService created")
        val settings = SettingsRepository(applicationContext)
        val dao = AppDatabase.getInstance(applicationContext).blockedCallDao()
        screener = CallScreener(settings, dao)
        createNotificationChannel()
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
        Log.d(TAG, "CallBlockerService destroyed")
    }

    override fun onScreenCall(callDetails: Call.Details) {
        Log.d(TAG, "onScreenCall - incoming call")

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
        val extras = callDetails.extras
        if (extras != null && !extras.isEmpty) {
            for (key in extras.keySet()) {
                Log.d(TAG, "extras[$key]: ${extras.get(key)}")
            }
        } else {
            Log.d(TAG, "extras: (empty)")
        }
        val intentExtras = callDetails.intentExtras
        if (intentExtras != null && !intentExtras.isEmpty) {
            for (key in intentExtras.keySet()) {
                Log.d(TAG, "intentExtras[$key]: ${intentExtras.get(key)}")
            }
        } else {
            Log.d(TAG, "intentExtras: (empty)")
        }
        Log.d(TAG, "===== End Call.Details dump =====")
    }

    private suspend fun processCall(callDetails: Call.Details): CallResponse {
        dumpCallDetails(callDetails)

        val number = callDetails.handle?.schemeSpecificPart
        val metadata = CallMetadata(
            isContact = ContactsHelper.isContact(applicationContext, number),
            verificationStatus = VerificationStatus.fromConnectionStatus(
                callDetails.callerNumberVerificationStatus
            ),
            callerDisplayName = callDetails.callerDisplayName
        )
        Log.d(TAG, "Evaluation — isContact: ${metadata.isContact}, verification: ${metadata.verificationStatus}, hasDisplayName: ${!metadata.callerDisplayName.isNullOrBlank()}")
        val result = screener.evaluate(metadata)

        Log.d(TAG, "Screening result — shouldBlock: ${result.shouldBlock}, action: ${result.action}")
        if (!result.shouldBlock) return CallResponseSpec.allow().toCallResponse()

        try {
            screener.logBlockedCall(
                number ?: getString(R.string.unknown_number_short),
                result.action
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to log blocked call: ${e.message}", e)
        }

        if (result.action == BlockingAction.NOTIFY) {
            try {
                showNotification(number ?: getString(R.string.unknown_number))
            } catch (e: Exception) {
                Log.e(TAG, "Failed to show notification: ${e.message}", e)
            }
        }

        Log.d(TAG, "Blocking call with mode: ${result.action}")
        return CallResponseSpec.reject(result.action).toCallResponse()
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
        val manager = getSystemService(NotificationManager::class.java)
        if (manager == null) {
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
        val manager = getSystemService(NotificationManager::class.java)
        if (manager == null) {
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
