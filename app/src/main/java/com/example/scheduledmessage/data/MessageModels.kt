package com.example.scheduledmessage.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class MessageStatus {
    Draft,
    Pending,
    Sent,
    Failed,
    Cancelled
}

enum class SendType {
    Immediate,
    Scheduled
}

enum class ScheduleType {
    Once,
    Daily,
    WeeklyDays
}

data class DeviceContact(
    val id: String,
    val name: String,
    val phoneNumber: String
)

data class SimOption(
    val subscriptionId: Int,
    val slotIndex: Int,
    val label: String
)

@Entity(tableName = "contact_groups")
data class ContactGroupEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val groupName: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "group_members",
    foreignKeys = [
        ForeignKey(
            entity = ContactGroupEntity::class,
            parentColumns = ["id"],
            childColumns = ["groupId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("groupId")]
)
data class GroupMemberEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val groupId: Long,
    val contactName: String,
    val phoneNumber: String,
    val contactId: String?
)

@Entity(tableName = "scheduled_messages")
data class ScheduledMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val messageBody: String,
    val scheduledAt: Long,
    val nextRunAt: Long,
    val scheduleType: ScheduleType,
    val timeOfDayMinutes: Int,
    val daysOfWeekMask: Int,
    val simSlot: Int,
    val subscriptionId: Int,
    val status: MessageStatus,
    val createdAt: Long = System.currentTimeMillis(),
    val sentAt: Long? = null,
    val failureReason: String? = null
)

@Entity(
    tableName = "scheduled_recipients",
    foreignKeys = [
        ForeignKey(
            entity = ScheduledMessageEntity::class,
            parentColumns = ["id"],
            childColumns = ["scheduledMessageId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("scheduledMessageId")]
)
data class ScheduledRecipientEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val scheduledMessageId: Long,
    val contactName: String,
    val phoneNumber: String,
    val sendStatus: MessageStatus,
    val failureReason: String? = null
)

@Entity(tableName = "message_logs")
data class MessageLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val messageBody: String,
    val recipientPhone: String,
    val simSlot: Int,
    val subscriptionId: Int,
    val sendType: SendType,
    val status: MessageStatus,
    val createdAt: Long = System.currentTimeMillis(),
    val sentAt: Long? = null,
    val failureReason: String? = null
)
