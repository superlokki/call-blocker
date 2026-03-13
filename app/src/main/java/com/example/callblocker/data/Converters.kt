package com.example.callblocker.data

import android.util.Log
import androidx.room.TypeConverter

class Converters {
    companion object {
        private const val TAG = "CallBlocker"
    }

    @TypeConverter
    fun fromBlockingAction(action: BlockingAction): String = action.name

    // Fallback to NOTIFY for forward-compatibility: if a newer app version writes an
    // unknown action, the older version defaults to the safest user-visible mode.
    @TypeConverter
    fun toBlockingAction(value: String): BlockingAction =
        try {
            BlockingAction.valueOf(value)
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Unknown BlockingAction '$value' in database, defaulting to NOTIFY", e)
            BlockingAction.NOTIFY
        }
}
