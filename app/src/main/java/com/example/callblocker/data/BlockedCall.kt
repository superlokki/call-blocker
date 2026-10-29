package com.example.callblocker.data

import android.util.Log
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

private const val TAG = "CallBlocker"

enum class BlockingAction {
    SILENT ,
    NOTIFY ,
    VOICEMAIL;

    companion object {
        fun parseOrDefault(
            value : String?
        ) : BlockingAction {
            if (value == null) return NOTIFY
            return try {
                valueOf(value)
            } catch (e : IllegalArgumentException) {
                Log.w(TAG , "Unknown BlockingAction '$value', defaulting to NOTIFY" , e)
                NOTIFY
            }
        }
    }
}

// Note: data class copy() does NOT re-execute the init block, so callers
// could bypass validation via copy(number = ""). This is acceptable because
// BlockedCall is only constructed in CallScreener.logBlockedCall and tests.
@Entity(
    tableName = "blocked_calls" ,
    indices = [
        Index(value = ["timestamp"]) ,
        Index(value = ["number"])
    ]
)
data class BlockedCall(
    @PrimaryKey(autoGenerate = true)
    val id : Long = 0 ,
    val number : String ,
    val timestamp : Long ,
    val action : BlockingAction
) {
    init {
        require(number.isNotBlank()) { "number must not be blank" }
        require(timestamp > 0) { "timestamp must be positive" }
    }
}
