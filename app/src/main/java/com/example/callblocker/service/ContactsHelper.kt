package com.example.callblocker.service

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.util.Log
import androidx.core.content.ContextCompat

object ContactsHelper {

    private const val TAG = "CallBlocker"

    /**
     * Returns `true` (treat as contact) whenever we cannot determine contact status,
     * implementing the fail-safe principle. This ensures calls are never blocked due
     * to permission or query failures.
     */
    fun isContact(context: Context, phoneNumber: String?): Boolean {
        if (phoneNumber.isNullOrBlank()) return false

        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            Log.w(TAG, "READ_CONTACTS permission not granted, allowing call")
            return true
        }

        return try {
            val uri = Uri.withAppendedPath(
                ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                Uri.encode(phoneNumber)
            )
            val cursor = context.contentResolver.query(
                uri,
                arrayOf(ContactsContract.PhoneLookup._ID),
                null, null, null
            )
            if (cursor == null) {
                Log.w(TAG, "Contacts query returned null, allowing call as safety measure")
                return true
            }
            cursor.use { it.moveToFirst() }
        } catch (e: SecurityException) {
            Log.e(TAG, "SecurityException querying contacts, allowing call", e)
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to query contacts, allowing call", e)
            true
        }
    }
}
