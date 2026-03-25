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
     * Checks whether [phoneNumber] belongs to a known contact.
     *
     * Fail-safe principle: returns `true` (treat as contact → allow the call) whenever
     * contact status cannot be determined due to missing permissions, query failures,
     * or null cursor — ensuring calls are never blocked by infrastructure errors.
     *
     * Null/blank numbers are a separate case: they represent unidentifiable callers
     * (private/restricted numbers) and return `false` so they are subject to blocking
     * rules. This is an intentional product decision, not a failure scenario.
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
