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

enum class FilterMode {
    ALL_UNKNOWN ,
    ARCEP_AND_SUSPECTS;

    companion object {
        fun parseOrDefault(value : String?) : FilterMode {
            if (value == null) return ALL_UNKNOWN
            return try {
                valueOf(value)
            } catch (e : IllegalArgumentException) {
                Log.w(TAG , "Unknown FilterMode '$value', defaulting to ALL_UNKNOWN" , e)
                ALL_UNKNOWN
            }
        }
    }
}

enum class BlockReason {
    UNKNOWN_CALLER ,
    ARCEP_TELEMARKETING ,
    SPOOFED_NUMBER;

    companion object {
        fun parseOrDefault(value : String?) : BlockReason {
            if (value == null) return UNKNOWN_CALLER
            return try {
                valueOf(value)
            } catch (e : IllegalArgumentException) {
                Log.w(TAG , "Unknown BlockReason '$value', defaulting to UNKNOWN_CALLER" , e)
                UNKNOWN_CALLER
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
    val action : BlockingAction ,
    val reason : BlockReason = BlockReason.UNKNOWN_CALLER
) {
    init {
        require(number.isNotBlank()) { "number must not be blank" }
        require(timestamp > 0) { "timestamp must be positive" }
    }
}
