package com.example.callblocker.service

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.CallLog
import android.util.Log
import androidx.core.content.ContextCompat

object CallLogHelper {

    private const val TAG = "CallBlocker"

    /**
     * Deletes system call log entries matching the given [numbers].
     *
     * First attempts exact string matching against `CallLog.Calls.NUMBER`.
     * If that finds no entries, falls back to the system's normalized phone
     * number comparison via `CONTENT_FILTER_URI` to handle format differences
     * (e.g. "+33612345678" vs "0612345678").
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
            // Fast path: exact string match
            val placeholders = numbers.joinToString(",") { "?" }
            val deleted = context.contentResolver.delete(
                CallLog.Calls.CONTENT_URI,
                "${CallLog.Calls.NUMBER} IN ($placeholders)",
                numbers.toTypedArray()
            )
            if (deleted > 0) {
                Log.d(TAG, "Deleted $deleted entries from system call log (exact match)")
                return deleted
            }

            // Fallback: normalized phone number matching via CONTENT_FILTER_URI
            Log.d(TAG, "Exact match deleted 0 entries, trying normalized match for ${numbers.size} numbers")
            deleteByNormalizedMatch(context, numbers)
        } catch (e: SecurityException) {
            Log.e(TAG, "SecurityException deleting call log entries", e)
            0
        } catch (e: Exception) {
            Log.e(TAG, "Failed to delete call log entries", e)
            0
        }
    }

    /**
     * Queries call log entries using the system's phone number normalization
     * (`CONTENT_FILTER_URI`), then deletes matched entries by `_ID`.
     */
    private fun deleteByNormalizedMatch(context: Context, numbers: List<String>): Int {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG)
            != PackageManager.PERMISSION_GRANTED
        ) {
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
                null, null, null
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    idsToDelete.add(cursor.getString(0))
                }
            }
        }

        if (idsToDelete.isEmpty()) {
            Log.w(TAG, "No call log entries found for ${numbers.size} numbers (normalized match)")
            return 0
        }

        val idPlaceholders = idsToDelete.joinToString(",") { "?" }
        val deleted = context.contentResolver.delete(
            CallLog.Calls.CONTENT_URI,
            "${CallLog.Calls._ID} IN ($idPlaceholders)",
            idsToDelete.toTypedArray()
        )
        Log.d(TAG, "Deleted $deleted entries from system call log (normalized match)")
        return deleted
    }
}
