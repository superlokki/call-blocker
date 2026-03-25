package com.example.callblocker.service

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CallLog
import android.util.Log
import androidx.core.content.ContextCompat

object CallLogHelper {

    private const val TAG = "CallBlocker"

    /**
     * Deletes system call log entries matching the given [numbers].
     *
     * Uses exact string matching against `CallLog.Calls.NUMBER`. Numbers stored
     * in E.164 format (e.g. "+33612345678") may not match entries stored in local
     * format (e.g. "0612345678") by the system — this is a best-effort cleanup.
     *
     * @return the number of entries deleted, or 0 on error/missing permission.
     */
    fun deleteNumbers(context: Context, numbers: List<String>): Int {
        if (numbers.isEmpty()) return 0

        if (ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALL_LOG)
            != PackageManager.PERMISSION_GRANTED
        ) {
            Log.w(TAG, "WRITE_CALL_LOG permission not granted, skipping call log cleanup")
            return 0
        }

        return try {
            val placeholders = numbers.joinToString(",") { "?" }
            val deleted = context.contentResolver.delete(
                CallLog.Calls.CONTENT_URI,
                "${CallLog.Calls.NUMBER} IN ($placeholders)",
                numbers.toTypedArray()
            )
            Log.d(TAG, "Deleted $deleted entries from system call log")
            deleted
        } catch (e: SecurityException) {
            Log.e(TAG, "SecurityException deleting call log entries", e)
            0
        } catch (e: Exception) {
            Log.e(TAG, "Failed to delete call log entries", e)
            0
        }
    }
}
