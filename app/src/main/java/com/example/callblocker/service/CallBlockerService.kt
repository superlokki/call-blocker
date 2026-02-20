package com.example.callblocker.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.telecom.Call
import android.telecom.CallScreeningService
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.callblocker.R
import com.example.callblocker.data.AppDatabase
import com.example.callblocker.data.BlockedCall
import com.example.callblocker.data.BlockingAction
import com.example.callblocker.data.SettingsRepository
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

class CallBlockerService : CallScreeningService() {

    companion object {
        private const val TAG = "CallBlocker"
        private const val CHANNEL_ID = "blocked_calls"
        private const val PROCESS_TIMEOUT_MS = 4500L
    }

    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        Log.e(TAG, "Unhandled exception in CallBlockerService", throwable)
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO + exceptionHandler)
    private lateinit var settings: SettingsRepository
    private lateinit var dao: com.example.callblocker.data.BlockedCallDao

    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "CallBlockerService created")
        settings = SettingsRepository(applicationContext)
        dao = AppDatabase.getInstance(applicationContext).blockedCallDao()
        createNotificationChannel()
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
        Log.d(TAG, "CallBlockerService destroyed")
    }

    override fun onScreenCall(callDetails: Call.Details) {
        Log.d(TAG, "onScreenCall - incoming call")

        // respondToCall must be called synchronously before onScreenCall returns
        val response = runBlocking {
            try {
                withTimeoutOrNull(PROCESS_TIMEOUT_MS) {
                    processCall(callDetails)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to process call: ${e.message}", e)
                null
            }
        } ?: allowCall()

        respondToCall(callDetails, response)
    }

    private suspend fun processCall(callDetails: Call.Details): CallResponse {
        val enabled = settings.isBlockingEnabled.first()
        if (!enabled) return allowCall()

        val number = callDetails.handle?.schemeSpecificPart
        val isContact = ContactsHelper.isContact(applicationContext, number)
        if (isContact) return allowCall()

        val mode = settings.blockingMode.first()

        // Log blocked call - never let logging failure prevent blocking
        try {
            logBlockedCall(number, mode)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to log blocked call: ${e.message}", e)
        }

        // Show notification - never let notification failure prevent blocking
        if (mode == BlockingAction.NOTIFY) {
            try {
                showNotification(number ?: getString(R.string.unknown_number))
            } catch (e: Exception) {
                Log.e(TAG, "Failed to show notification: ${e.message}", e)
            }
        }

        Log.d(TAG, "Blocking call with mode: $mode")
        return rejectCall(mode)
    }

    private fun allowCall(): CallResponse {
        return CallResponse.Builder()
            .setDisallowCall(false)
            .setSkipCallLog(false)
            .setSkipNotification(false)
            .build()
    }

    private fun rejectCall(mode: BlockingAction): CallResponse {
        return CallResponse.Builder()
            .setDisallowCall(true)
            .setRejectCall(mode == BlockingAction.VOICEMAIL)
            .setSkipCallLog(false)
            .setSkipNotification(mode == BlockingAction.SILENT)
            .setSilenceCall(true)
            .build()
    }

    private suspend fun logBlockedCall(number: String?, mode: BlockingAction) {
        dao.insert(
            BlockedCall(
                number = number ?: getString(R.string.unknown_number_short),
                timestamp = System.currentTimeMillis(),
                action = mode
            )
        )
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID, getString(R.string.notification_channel_name), NotificationManager.IMPORTANCE_DEFAULT
        )
        manager.createNotificationChannel(channel)
    }

    private fun showNotification(number: String) {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(getString(R.string.notification_text, number))
            .setAutoCancel(true)
            .build()
        manager.notify(number.hashCode(), notification)
    }
}
