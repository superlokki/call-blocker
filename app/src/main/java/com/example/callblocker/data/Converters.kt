package com.example.callblocker.data

import androidx.room.TypeConverter

class Converters {
    @TypeConverter
    fun fromBlockingAction(action: BlockingAction): String = action.name

    @TypeConverter
    fun toBlockingAction(value: String): BlockingAction =
        try {
            BlockingAction.valueOf(value)
        } catch (_: IllegalArgumentException) {
            BlockingAction.NOTIFY
        }
}
