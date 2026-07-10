package com.example.scheduledmessage.data

import androidx.room.Embedded
import androidx.room.Relation

data class ScheduledMessageWithRecipients(
    @Embedded val message: ScheduledMessageEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "scheduledMessageId"
    )
    val recipients: List<ScheduledRecipientEntity>
)
