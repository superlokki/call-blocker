package com.example.callblocker.service

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CallLog
import android.util.Log
import androidx.core.content.ContextCompat

object CallLogHelper {

    private const val TAG = "CallBlocker"

    fun deleteNumbers(context: Context, numbers: List<String>): Int {
        if (numbers.isEmpty()) return 0

        if (ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALL_LOG)
            != PackageManager.PERMISSION_GRANTED
        ) {
            Log.w(TAG, "WRITE_CALL_LOG permission not granted, skipping call log cleanup")
            return 0
        }

        var totalDeleted = 0
        for (number in numbers) {
            try {
                val deleted = context.contentResolver.delete(
                    CallLog.Calls.CONTENT_URI,
                    "${CallLog.Calls.NUMBER} = ?",
                    arrayOf(number)
                )
                totalDeleted += deleted
            } catch (e: SecurityException) {
                Log.e(TAG, "SecurityException deleting call log entry for $number", e)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to delete call log entry for $number", e)
            }
        }
        Log.d(TAG, "Deleted $totalDeleted entries from system call log")
        return totalDeleted
    }
}
