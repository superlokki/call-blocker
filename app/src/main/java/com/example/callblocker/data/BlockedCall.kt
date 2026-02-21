package com.example.callblocker.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

enum class BlockingAction {
    SILENT, NOTIFY, VOICEMAIL
}

@Entity(
    tableName = "blocked_calls",
    indices = [
        Index(value = ["timestamp"]),
        Index(value = ["number"])
    ]
)
data class BlockedCall(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val number: String,
    val timestamp: Long,
    val action: BlockingAction
)
