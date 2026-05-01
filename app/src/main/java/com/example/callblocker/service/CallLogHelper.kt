package com.example.callblocker.service

import android.Manifest
import android.content.Context
import android.net.Uri
import android.provider.CallLog
import android.util.Log
import com.example.callblocker.hasPermission

object CallLogHelper {

    private const val TAG = "CallBlocker"

    /**
     * Deletes matching entries from the system call log when the platform allows it.
     *
     * This remains best-effort: retail devices may ignore or deny call-log access for
     * third-party screening apps, so failures are treated as non-fatal.
     */
    fun deleteNumbers(context: Context, numbers: List<String>): Int {
        if (numbers.isEmpty()) return 0

        if (!context.hasPermission(Manifest.permission.WRITE_CALL_LOG)) {
            Log.w(TAG, "WRITE_CALL_LOG permission not granted, skipping call log cleanup")
            return 0
        }

        return try {
            val placeholders = numbers.joinToString(",") { "?" }
            val exactDeleted = context.contentResolver.delete(
                CallLog.Calls.CONTENT_URI,
                "${CallLog.Calls.NUMBER} IN ($placeholders)",
                numbers.toTypedArray()
            )

            val normalizedDeleted = deleteByNormalizedMatch(context, numbers)
            exactDeleted + normalizedDeleted
        } catch (e: SecurityException) {
            Log.e(TAG, "SecurityException deleting call log entries", e)
            0
        } catch (e: Exception) {
            Log.e(TAG, "Failed to delete call log entries", e)
            0
        }
    }

    private fun deleteByNormalizedMatch(context: Context, numbers: List<String>): Int {
        if (!context.hasPermission(Manifest.permission.READ_CALL_LOG)) {
            Log.w(TAG, "READ_CALL_LOG permission not granted, skipping normalized match")
            return 0
        }

        val idsToDelete = mutableSetOf<String>()
        for (number in numbers) {
            val filterUri = Uri.withAppendedPath(
                CallLog.Calls.CONTENT_FILTER_URI,
                Uri.encode(number)
            )
            context.contentResolver.query(
                filterUri,
                arrayOf(CallLog.Calls._ID),
                null,
                null,
                null
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    idsToDelete.add(cursor.getString(0))
                }
            }
        }

        if (idsToDelete.isEmpty()) return 0

        val placeholders = idsToDelete.joinToString(",") { "?" }
        return context.contentResolver.delete(
            CallLog.Calls.CONTENT_URI,
            "${CallLog.Calls._ID} IN ($placeholders)",
            idsToDelete.toTypedArray()
        )
    }
}
