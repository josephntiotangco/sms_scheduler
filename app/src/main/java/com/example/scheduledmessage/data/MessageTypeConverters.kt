package com.example.scheduledmessage.data

import androidx.room.TypeConverter

class MessageTypeConverters {
    @TypeConverter
    fun toMessageStatus(value: String): MessageStatus = MessageStatus.valueOf(value)

    @TypeConverter
    fun fromMessageStatus(value: MessageStatus): String = value.name

    @TypeConverter
    fun toSendType(value: String): SendType = SendType.valueOf(value)

    @TypeConverter
    fun fromSendType(value: SendType): String = value.name

    @TypeConverter
    fun toScheduleType(value: String): ScheduleType = ScheduleType.valueOf(value)

    @TypeConverter
    fun fromScheduleType(value: ScheduleType): String = value.name
}
