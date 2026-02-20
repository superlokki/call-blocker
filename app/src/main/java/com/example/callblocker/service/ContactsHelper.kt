package com.example.callblocker.service

import android.content.Context
import android.net.Uri
import android.provider.ContactsContract

object ContactsHelper {

    fun isContact(context: Context, phoneNumber: String?): Boolean {
        if (phoneNumber.isNullOrBlank()) return false
        val uri = Uri.withAppendedPath(
            ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
            Uri.encode(phoneNumber)
        )
        context.contentResolver.query(
            uri,
            arrayOf(ContactsContract.PhoneLookup._ID),
            null, null, null
        )?.use { cursor ->
            return cursor.moveToFirst()
        }
        return false
    }
}
