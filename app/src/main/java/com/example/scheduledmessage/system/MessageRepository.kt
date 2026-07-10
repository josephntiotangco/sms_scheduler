package com.example.scheduledmessage.system

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.scheduledmessage.data.ContactGroupEntity
import com.example.scheduledmessage.data.DeviceContact
import com.example.scheduledmessage.data.GroupMemberEntity
import com.example.scheduledmessage.data.MessageDao
import com.example.scheduledmessage.data.MessageLogEntity
import com.example.scheduledmessage.data.MessageStatus
import com.example.scheduledmessage.data.ScheduleType
import com.example.scheduledmessage.data.ScheduledMessageEntity
import com.example.scheduledmessage.data.ScheduledRecipientEntity
import com.example.scheduledmessage.data.SendType
import com.example.scheduledmessage.data.SimOption
import java.util.concurrent.TimeUnit

class MessageRepository(
    private val context: Context,
    private val dao: MessageDao,
    private val smsGateway: SmsGateway
) {
    val groups = dao.observeGroups()
    val scheduledMessages = dao.observeScheduledMessages()
    val recentLogs = dao.observeRecentLogs()

    suspend fun createGroup(name: String, contacts: List<DeviceContact>): Long {
        val trimmedName = name.trim()
        require(trimmedName.isNotBlank()) { "Group name is required." }
        require(contacts.isNotEmpty()) { "Select at least one contact." }

        val groupId = dao.insertGroup(ContactGroupEntity(groupName = trimmedName))
        dao.insertGroupMembers(
            contacts.map {
                GroupMemberEntity(
                    groupId = groupId,
                    contactName = it.name,
                    phoneNumber = it.phoneNumber,
                    contactId = it.id
                )
            }
        )
        return groupId
    }

    suspend fun deleteGroup(groupId: Long) = dao.deleteGroup(groupId)

    fun observeGroupMembers(groupId: Long) = dao.observeGroupMembers(groupId)

    suspend fun sendNow(body: String, recipients: List<DeviceContact>, sim: SimOption): List<SmsSendResult> {
        validateMessage(body, recipients)
        return recipients.map { contact ->
            val result = smsGateway.sendSms(contact.phoneNumber, body, sim.subscriptionId)
            dao.insertMessageLog(
                MessageLogEntity(
                    messageBody = body.trim(),
                    recipientPhone = contact.phoneNumber,
                    simSlot = sim.slotIndex,
                    subscriptionId = sim.subscriptionId,
                    sendType = SendType.Immediate,
                    status = if (result.success) MessageStatus.Sent else MessageStatus.Failed,
                    sentAt = if (result.success) System.currentTimeMillis() else null,
                    failureReason = result.failureReason
                )
            )
            result
        }
    }

    suspend fun scheduleMessage(
        body: String,
        recipients: List<DeviceContact>,
        scheduledAt: Long,
        scheduleType: ScheduleType,
        timeOfDayMinutes: Int,
        daysOfWeekMask: Int,
        sim: SimOption
    ): Long {
        validateMessage(body, recipients)
        if (scheduleType == ScheduleType.WeeklyDays) {
            require(daysOfWeekMask != 0) { "Select at least one day." }
        }

        val nextRunAt = ScheduleCalculator.nextRunAt(
            scheduleType = scheduleType,
            onceAt = scheduledAt,
            timeOfDayMinutes = timeOfDayMinutes,
            daysOfWeekMask = daysOfWeekMask
        )
        require(nextRunAt > System.currentTimeMillis()) { "Scheduled time must be in the future." }

        val messageId = dao.insertScheduledMessage(
            ScheduledMessageEntity(
                messageBody = body.trim(),
                scheduledAt = scheduledAt,
                nextRunAt = nextRunAt,
                scheduleType = scheduleType,
                timeOfDayMinutes = timeOfDayMinutes,
                daysOfWeekMask = daysOfWeekMask,
                simSlot = sim.slotIndex,
                subscriptionId = sim.subscriptionId,
                status = MessageStatus.Pending
            )
        )
        dao.insertScheduledRecipients(
            recipients.map {
                ScheduledRecipientEntity(
                    scheduledMessageId = messageId,
                    contactName = it.name,
                    phoneNumber = it.phoneNumber,
                    sendStatus = MessageStatus.Pending
                )
            }
        )
        enqueueSendWork(context, messageId, nextRunAt)
        return messageId
    }

    suspend fun cancelScheduledMessage(messageId: Long) {
        dao.updateScheduledStatus(messageId, MessageStatus.Cancelled, null)
        WorkManager.getInstance(context).cancelUniqueWork(workName(messageId))
    }

    suspend fun retryScheduledMessage(messageId: Long) {
        val item = dao.getScheduledMessage(messageId) ?: return
        val scheduledAt = maxOf(System.currentTimeMillis() + TimeUnit.MINUTES.toMillis(1), item.message.nextRunAt)
        dao.updateScheduledMessage(
            item.message.copy(
                status = MessageStatus.Pending,
                nextRunAt = scheduledAt,
                failureReason = null
            )
        )
        enqueueSendWork(context, messageId, scheduledAt)
    }

    private fun validateMessage(body: String, recipients: List<DeviceContact>) {
        require(recipients.isNotEmpty()) { "Select at least one recipient." }
        require(body.isNotBlank()) { "Message body is required." }
    }
}

fun enqueueSendWork(context: Context, messageId: Long, nextRunAt: Long) {
    val delay = (nextRunAt - System.currentTimeMillis()).coerceAtLeast(0)
    val request = OneTimeWorkRequestBuilder<SmsSendWorker>()
        .setInitialDelay(delay, TimeUnit.MILLISECONDS)
        .setInputData(workDataOf(SmsSendWorker.KEY_MESSAGE_ID to messageId))
        .addTag(SmsSendWorker.TAG)
        .build()

    WorkManager.getInstance(context).enqueueUniqueWork(
        workName(messageId),
        ExistingWorkPolicy.REPLACE,
        request
    )
}

fun workName(messageId: Long): String = "scheduled-sms-$messageId"
