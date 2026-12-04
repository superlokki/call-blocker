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
import com.example.callblocker.R
import com.example.callblocker.data.AppDatabase
import com.example.callblocker.data.ArcepRepository
import com.example.callblocker.data.BlockReason
import com.example.callblocker.data.BlockingAction
import com.example.callblocker.data.SettingsRepository
import com.example.callblocker.hasPermission
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.milliseconds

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

        private val CALL_LOG_CLEANUP_DELAYS_MS = longArrayOf(1_000L , 3_000L , 8_000L)

        // Separate scope for post-screening call log cleanup so delayed retries survive
        // Telecom unbinding and destroying CallBlockerService right after respondToCall().
        private val cleanupScope = CoroutineScope(
            SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _ , throwable ->
                Log.e(TAG , "Unhandled exception in call log cleanup" , throwable)
            }
        )
    }

    private val exceptionHandler = CoroutineExceptionHandler { _ , throwable ->
        Log.e(
            TAG ,
            "Unhandled exception escaped all inner catch blocks in CallBlockerService" ,
            throwable
        )
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO + exceptionHandler)
    private var screener : CallScreener? = null
    private var arcepRepository : ArcepRepository? = null
    private val notificationManager by lazy { getSystemService(NotificationManager::class.java) }
    private val allowResponse by lazy { CallResponseSpec.allow().toCallResponse() }

    override fun onCreate() {
        super.onCreate()
        logDebug("CallBlockerService created")
        createNotificationChannel()
        try {
            val settings = SettingsRepository(applicationContext)
            // Initial value is null so processCall() awaits real persisted DataStore preferences
            // instead of evaluating against hardcoded defaults on cold start.
            val cachedSettings = settings.screeningSettings
                .stateIn(scope , SharingStarted.Eagerly , null)
            val db = AppDatabase.getInstance(applicationContext)
            screener = CallScreener(cachedSettings , db.blockedCallDao())
            arcepRepository = ArcepRepository(db.arcepRangeDao() , settings)
        } catch (e : Exception) {
            Log.e(
                TAG ,
                "Failed to initialize CallBlockerService — calls will be allowed through" ,
                e
            )
            showInitFailureNotification()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
        logDebug("CallBlockerService destroyed")
    }

    override fun onScreenCall(callDetails : Call.Details) {
        // Only screen incoming calls — outgoing calls must always pass through
        if (callDetails.callDirection != Call.Details.DIRECTION_INCOMING) {
            logDebug("onScreenCall - outgoing/unknown direction, allowing")
            respondToCall(callDetails , allowResponse)
            return
        }
        logDebug("onScreenCall - incoming call")

        // If initialization failed, allow the call through (fail-open)
        val screener = this.screener
        if (screener == null) {
            Log.e(TAG , "Screener not initialized, allowing call through")
            respondToCall(callDetails , allowResponse)
            return
        }

        scope.launch {
            val response = try {
                withTimeoutOrNull(PROCESS_TIMEOUT_MS.milliseconds) {
                    processCall(callDetails , screener)
                }
            } catch (e : CancellationException) {
                throw e
            } catch (e : Exception) {
                Log.e(TAG , "Failed to process call: ${e.message}" , e)
                null
            } ?: allowResponse

            try {
                respondToCall(callDetails , response)
            } catch (e : RemoteException) {
                Log.e(TAG , "Failed to send call response (binder dead)" , e)
            }
        }
    }

    private fun dumpCallDetails(callDetails : Call.Details) {
        if (! Log.isLoggable(TAG , Log.DEBUG)) return

        logDebug("===== Call.Details dump =====")
        logDebug("handle: ${callDetails.handle}")
        logDebug("handle.schemeSpecificPart: ${callDetails.handle?.schemeSpecificPart}")
        logDebug("handlePresentation: ${callDetails.handlePresentation}")
        logDebug("callerNumberVerificationStatus: ${callDetails.callerNumberVerificationStatus}")
        logDebug("callDirection: ${callDetails.callDirection}")
        logDebug("accountHandle: ${callDetails.accountHandle}")
        logDebug("callProperties: ${callDetails.callProperties}")
        logDebug("callCapabilities: ${callDetails.callCapabilities}")
        logDebug("creationTimeMillis: ${callDetails.creationTimeMillis}")
        logBundle("extras" , callDetails.extras)
        logBundle("intentExtras" , callDetails.intentExtras)
        logDebug("===== End Call.Details dump =====")
    }

    @Suppress("DEPRECATION") // Bundle.get() is the only way to dump unknown-typed extras
    private fun logBundle(label : String , bundle : Bundle?) {
        if (! Log.isLoggable(TAG , Log.DEBUG)) return

        if (bundle != null && ! bundle.isEmpty) {
            for (key in bundle.keySet()) {
                logDebug("$label[$key]: ${bundle.get(key)}")
            }
        } else {
            logDebug("$label: (empty)")
        }
    }

    private suspend fun processCall(
        callDetails : Call.Details ,
        screener : CallScreener
    ) : CallResponse {
        dumpCallDetails(callDetails)

        // Await real persisted settings before deciding (prevents cold-start race condition)
        val currentSettings = screener.awaitSettings()

        // Fast path: skip contacts and ARCEP queries when blocking is disabled
        if (! currentSettings.isBlockingEnabled) {
            logDebug("Blocking disabled, allowing call without contacts query")
            return allowResponse
        }

        val number = callDetails.handle?.schemeSpecificPart
        val isContact = ContactsHelper.isContact(applicationContext , number)
        val arcepMatch = if (! isContact) {
            arcepRepository?.matchTelemarketing(number)
        } else {
            null
        }
        val metadata = CallMetadata(
            isContact = isContact ,
            verificationStatus = VerificationStatus.fromConnectionStatus(
                callDetails.callerNumberVerificationStatus
            ) ,
            isArcepTelemarketing = arcepMatch != null
        )
        logDebug(
            "Evaluation — isContact: ${metadata.isContact}, " +
                    "arcep: ${metadata.isArcepTelemarketing} (op=${arcepMatch?.operatorCode}), " +
                    "verification: ${metadata.verificationStatus}, " +
                    "filterMode: ${currentSettings.filterMode}"
        )

        return when (val decision = screener.evaluate(metadata , currentSettings)) {
            is ScreeningDecision.Allow -> {
                logDebug("Screening result — allow")
                allowResponse
            }

            is ScreeningDecision.Block -> {
                logDebug(
                    "Screening result — block with action: ${decision.action}, " +
                            "reason: ${decision.reason}"
                )

                try {
                    screener.logBlockedCall(
                        number ?: getString(R.string.unknown_number_short) ,
                        decision
                    )
                } catch (e : Exception) {
                    Log.e(TAG , "Failed to log blocked call: ${e.message}" , e)
                }

                if (decision.action == BlockingAction.NOTIFY) {
                    try {
                        showNotification(
                            number = number ?: getString(R.string.unknown_number) ,
                            reason = decision.reason
                        )
                    } catch (e : Exception) {
                        Log.e(TAG , "Failed to show notification: ${e.message}" , e)
                    }
                }

                scheduleSystemCallLogCleanup(number , System.currentTimeMillis())
                CallResponseSpec.reject(decision.action).toCallResponse()
            }
        }
    }

    private fun scheduleSystemCallLogCleanup(number : String? , blockedAtMillis : Long) {
        if (number.isNullOrBlank()) return

        val appContext = applicationContext
        cleanupScope.launch {
            if (! CallLogHelper.hasCallLogPermissions(appContext)) {
                Log.w(
                    TAG ,
                    "Call log permissions not granted, cannot clean blocked call from Phone"
                )
                return@launch
            }

            for (delayMs in CALL_LOG_CLEANUP_DELAYS_MS) {
                delay(delayMs.milliseconds)
                val deleted = CallLogHelper.deleteRecentNumber(
                    context = appContext ,
                    number = number ,
                    blockedAtMillis = blockedAtMillis
                )
                if (deleted > 0) {
                    logDebug("Deleted $deleted recent blocked entries from system call log")
                    return@launch
                }
            }
        }
    }

    private fun logDebug(message : String) {
        if (Log.isLoggable(TAG , Log.DEBUG)) {
            Log.d(TAG , message)
        }
    }

    private fun CallResponseSpec.toCallResponse() : CallResponse {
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
            Log.e(TAG , "NotificationManager unavailable, cannot create channel")
            return
        }
        val channel = NotificationChannel(
            CHANNEL_ID ,
            getString(R.string.notification_channel_name) ,
            NotificationManager.IMPORTANCE_DEFAULT
        )
        channel.lockscreenVisibility = Notification.VISIBILITY_PRIVATE
        manager.createNotificationChannel(channel)
    }

    private fun notificationManagerIfPermitted() : NotificationManager? {
        if (! hasPermission(Manifest.permission.POST_NOTIFICATIONS)) {
            Log.w(TAG , "POST_NOTIFICATIONS not granted, skipping notification")
            return null
        }
        return notificationManager ?: run {
            Log.e(TAG , "NotificationManager unavailable")
            null
        }
    }

    private fun showNotification(number : String , reason : BlockReason) {
        val manager = notificationManagerIfPermitted() ?: return
        val notificationText = when (reason) {
            BlockReason.ARCEP_TELEMARKETING ->
                getString(R.string.notification_text_arcep , number)

            BlockReason.SPOOFED_NUMBER ->
                getString(R.string.notification_text_spoofed , number)

            BlockReason.UNKNOWN_CALLER ->
                getString(R.string.notification_text , number)
        }
        val publicNotification = NotificationCompat.Builder(this , CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(getString(R.string.notification_text_public))
            .build()

        val notification = NotificationCompat.Builder(this , CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(notificationText)
            .setPublicVersion(publicNotification)
            .setAutoCancel(true)
            .build()
        // Unique per notification, avoids collision across service restarts (unlike AtomicInteger)
        val id = System.nanoTime().toInt().let { if (it == 0) 1 else it }
        manager.notify(id , notification)
    }

    private fun showInitFailureNotification() {
        try {
            val manager = notificationManagerIfPermitted() ?: return
            val notification = NotificationCompat.Builder(this , CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle(getString(R.string.notification_init_failure_title))
                .setContentText(getString(R.string.notification_init_failure_text))
                .setAutoCancel(true)
                .build()
            manager.notify(INIT_FAILURE_NOTIFICATION_ID , notification)
        } catch (e : Exception) {
            Log.e(TAG , "Failed to show init failure notification" , e)
        }
    }
}
