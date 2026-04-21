package com.example.callblocker.service

import android.Manifest
import android.content.Context
import android.net.Uri
import android.provider.ContactsContract
import android.util.Log
import com.example.callblocker.hasPermission

object ContactsHelper {

    private const val TAG = "CallBlocker"
    private val projection = arrayOf(ContactsContract.PhoneLookup._ID)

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

        if (!context.hasPermission(Manifest.permission.READ_CONTACTS)) {
            return allowForSafety("READ_CONTACTS permission not granted, allowing call")
        }

        return try {
            val uri = Uri.withAppendedPath(
                ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
                Uri.encode(phoneNumber)
            )
            val cursor = context.contentResolver.query(uri, projection, null, null, null)
            if (cursor == null) {
                return allowForSafety(
                    "Contacts query returned null, allowing call as safety measure"
                )
            }
            cursor.use { it.moveToFirst() }
        } catch (e: SecurityException) {
            allowForSafety("SecurityException querying contacts, allowing call", e)
        } catch (e: Exception) {
            allowForSafety("Failed to query contacts, allowing call", e)
        }
    }

    private fun allowForSafety(message: String, error: Throwable? = null): Boolean {
        if (error == null) {
            Log.w(TAG, message)
        } else {
            Log.e(TAG, message, error)
        }
        return true
    }
}
