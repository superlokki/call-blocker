package com.example.callblocker.service

import android.Manifest
import android.content.Context
import android.net.Uri
import android.provider.CallLog
import android.util.Log
import com.example.callblocker.BuildConfig
import com.example.callblocker.hasPermission

object CallLogHelper {

    private const val TAG = "CallBlocker"

    /**
     * Deletes system call log entries matching the given [numbers].
     *
     * Runs two passes: exact string matching, then normalized phone number
     * comparison via `CONTENT_FILTER_URI` to catch format differences
     * (e.g. "+33612345678" vs "0612345678"). Both passes always run so
     * that partial exact matches don't leave format-mismatched entries behind.
     *
     * @return the total number of entries deleted, or 0 on error/missing permission.
     */
    fun deleteNumbers(context: Context, numbers: List<String>): Int {
        if (numbers.isEmpty()) return 0

        if (!context.hasPermission(Manifest.permission.WRITE_CALL_LOG)) {
            Log.w(TAG, "WRITE_CALL_LOG permission not granted, skipping call log cleanup")
            return 0
        }

        return try {
            // Phase 1: exact string match (fast, no per-number queries)
            val placeholders = numbers.joinToString(",") { "?" }
            val exactDeleted = context.contentResolver.delete(
                CallLog.Calls.CONTENT_URI,
                "${CallLog.Calls.NUMBER} IN ($placeholders)",
                numbers.toTypedArray()
            )
            if (BuildConfig.DEBUG && exactDeleted > 0) {
                Log.d(TAG, "Deleted $exactDeleted entries from system call log (exact match)")
            }

            // Phase 2: normalized match for numbers the exact match may have missed
            // (entries already deleted in phase 1 won't appear in query results)
            val normalizedDeleted = deleteByNormalizedMatch(context, numbers)
            val total = exactDeleted + normalizedDeleted
            if (BuildConfig.DEBUG && total == 0) {
                Log.d(TAG, "No call log entries found for ${numbers.size} numbers")
            }
            total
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
                null, null, null
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    idsToDelete.add(cursor.getString(0))
                }
            }
        }

        if (idsToDelete.isEmpty()) return 0

        val idPlaceholders = idsToDelete.joinToString(",") { "?" }
        val deleted = context.contentResolver.delete(
            CallLog.Calls.CONTENT_URI,
            "${CallLog.Calls._ID} IN ($idPlaceholders)",
            idsToDelete.toTypedArray()
        )
        if (BuildConfig.DEBUG) Log.d(
            TAG,
            "Deleted $deleted entries from system call log (normalized match)"
        )
        return deleted
    }
}
