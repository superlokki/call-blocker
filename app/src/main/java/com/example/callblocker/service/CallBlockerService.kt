package com.example.callblocker.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.telecom.Call
import android.telecom.CallScreeningService
import androidx.core.app.NotificationCompat
import com.example.callblocker.R
import com.example.callblocker.data.AppDatabase
import com.example.callblocker.data.BlockedCall
import com.example.callblocker.data.BlockingAction
import com.example.callblocker.data.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import android.util.Log
import kotlinx.coroutines.launch

class CallBlockerService : CallScreeningService() {

    companion object {
        private const val TAG = "CallBlocker"
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var settings: SettingsRepository
    private lateinit var dao: com.example.callblocker.data.BlockedCallDao

    override fun onCreate() {
        super.onCreate()
        Log.d(TAG, "CallBlockerService created")
        settings = SettingsRepository(applicationContext)
        dao = AppDatabase.getInstance(applicationContext).blockedCallDao()
    }

    override fun onScreenCall(callDetails: Call.Details) {
        Log.d(TAG, "onScreenCall - number: ${callDetails.handle?.schemeSpecificPart}")
        scope.launch {
            val response = processCall(callDetails)
            respondToCall(callDetails, response)
        }
    }

    private suspend fun processCall(callDetails: Call.Details): CallResponse {
        val enabled = settings.isBlockingEnabled.first()
        Log.d(TAG, "Blocking enabled: $enabled")
        if (!enabled) return allowCall()

        val number = callDetails.handle?.schemeSpecificPart
        val isContact = ContactsHelper.isContact(applicationContext, number)
        Log.d(TAG, "Number: $number, isContact: $isContact")
        if (isContact) return allowCall()

        val mode = settings.blockingMode.first()
        Log.d(TAG, "Blocking call with mode: $mode")
        logBlockedCall(number, mode)

        if (mode == BlockingAction.NOTIFY) {
            showNotification(number ?: "Numero inconnu")
        }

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
            // Only actively reject (-> voicemail) for VOICEMAIL mode
            // SILENT and NOTIFY: caller hears ringing but phone doesn't ring
            .setRejectCall(mode == BlockingAction.VOICEMAIL)
            .setSkipCallLog(false)
            .setSkipNotification(mode == BlockingAction.SILENT)
            .setSilenceCall(true)
            .build()
    }

    private suspend fun logBlockedCall(number: String?, mode: BlockingAction) {
        dao.insert(
            BlockedCall(
                number = number ?: "Inconnu",
                timestamp = System.currentTimeMillis(),
                action = mode
            )
        )
    }

    private fun showNotification(number: String) {
        val manager = getSystemService(NotificationManager::class.java)
        val channelId = "blocked_calls"
        val channel = NotificationChannel(
            channelId, "Appels bloques", NotificationManager.IMPORTANCE_DEFAULT
        )
        manager.createNotificationChannel(channel)

        val notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Appel bloque")
            .setContentText("Numero: $number")
            .setAutoCancel(true)
            .build()

        manager.notify(number.hashCode(), notification)
    }
}
