package com.example.callblocker.data

import androidx.room.TypeConverter

class Converters {
    @TypeConverter
    fun fromBlockingAction(action : BlockingAction) : String = action.name

    @TypeConverter
    fun toBlockingAction(value : String) : BlockingAction = BlockingAction.parseOrDefault(value)

    @TypeConverter
    fun fromBlockReason(reason : BlockReason) : String = reason.name

    @TypeConverter
    fun toBlockReason(value : String) : BlockReason = BlockReason.parseOrDefault(value)
}
