package com.example.callblocker.service

import android.Manifest
import android.content.Context
import android.net.Uri
import android.provider.CallLog
import android.util.Log
import com.example.callblocker.hasPermission

object CallLogHelper {

    private const val TAG = "CallBlocker"
    private const val RECENT_CALL_LOG_WINDOW_MS = 5 * 60 * 1000L

    /**
     * Deletes matching entries from the system call log when the platform allows it.
     *
     * This remains best-effort: retail devices may ignore or deny call-log access for
     * third-party screening apps, so failures are treated as non-fatal.
     */
    fun deleteNumbers(context : Context , numbers : List<String>) : Int {
        return deleteNumbersSince(context , numbers , minDateMillis = null)
    }

    fun deleteRecentNumber(context : Context , number : String , blockedAtMillis : Long) : Int {
        return deleteNumbersSince(
            context = context ,
            numbers = listOf(number) ,
            minDateMillis = blockedAtMillis - RECENT_CALL_LOG_WINDOW_MS
        )
    }

    fun hasCallLogPermissions(context : Context) : Boolean =
        context.hasPermission(Manifest.permission.WRITE_CALL_LOG) &&
                context.hasPermission(Manifest.permission.READ_CALL_LOG)

    private fun deleteNumbersSince(
        context : Context ,
        numbers : List<String> ,
        minDateMillis : Long?
    ) : Int {
        if (numbers.isEmpty()) return 0

        if (! context.hasPermission(Manifest.permission.WRITE_CALL_LOG)) {
            Log.w(TAG , "WRITE_CALL_LOG permission not granted, skipping call log cleanup")
            return 0
        }

        return try {
            val placeholders = numbers.joinToString(",") { "?" }
            val dateClause = if (minDateMillis != null) " AND ${CallLog.Calls.DATE} >= ?" else ""
            val nonOutgoingClause = " AND ${CallLog.Calls.TYPE} != ${CallLog.Calls.OUTGOING_TYPE}"
            val selectionArgs = if (minDateMillis != null) {
                (numbers + minDateMillis.toString()).toTypedArray()
            } else {
                numbers.toTypedArray()
            }
            val exactDeleted = context.contentResolver.delete(
                CallLog.Calls.CONTENT_URI ,
                "${CallLog.Calls.NUMBER} IN ($placeholders)$dateClause$nonOutgoingClause" ,
                selectionArgs
            )

            val normalizedDeleted = deleteByNormalizedMatch(context , numbers , minDateMillis)
            exactDeleted + normalizedDeleted
        } catch (e : SecurityException) {
            Log.e(TAG , "SecurityException deleting call log entries" , e)
            0
        } catch (e : Exception) {
            Log.e(TAG , "Failed to delete call log entries" , e)
            0
        }
    }

    private fun deleteByNormalizedMatch(
        context : Context ,
        numbers : List<String> ,
        minDateMillis : Long?
    ) : Int {
        if (! context.hasPermission(Manifest.permission.READ_CALL_LOG)) {
            Log.w(TAG , "READ_CALL_LOG permission not granted, skipping normalized match")
            return 0
        }

        val idsToDelete = mutableSetOf<String>()
        for (number in numbers) {
            val filterUri = Uri.withAppendedPath(
                CallLog.Calls.CONTENT_FILTER_URI ,
                Uri.encode(number)
            )
            context.contentResolver.query(
                filterUri ,
                arrayOf(CallLog.Calls._ID , CallLog.Calls.DATE , CallLog.Calls.TYPE) ,
                null ,
                null ,
                null
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    val callDate = cursor.getLong(1)
                    val callType = cursor.getInt(2)
                    val matchesDate = minDateMillis == null || callDate >= minDateMillis
                    if (matchesDate && callType != CallLog.Calls.OUTGOING_TYPE) {
                        idsToDelete.add(cursor.getString(0))
                    }
                }
            }
        }

        if (idsToDelete.isEmpty()) return 0

        val placeholders = idsToDelete.joinToString(",") { "?" }
        return context.contentResolver.delete(
            CallLog.Calls.CONTENT_URI ,
            "${CallLog.Calls._ID} IN ($placeholders)" ,
            idsToDelete.toTypedArray()
        )
    }
}
