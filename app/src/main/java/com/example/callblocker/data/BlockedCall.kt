package com.example.callblocker.data

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class BlockingAction {
    SILENT, NOTIFY, VOICEMAIL
}

@Entity(tableName = "blocked_calls")
data class BlockedCall(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val number: String,
    val timestamp: Long,
    val action: BlockingAction
)
