package com.example.scheduledmessage.system

import android.content.Context
import com.example.scheduledmessage.data.AppDatabase
import com.example.scheduledmessage.data.MessageLogEntity
import com.example.scheduledmessage.data.MessageStatus
import com.example.scheduledmessage.data.SendType

//JT-2026/07/12 - add scheduled message sender
object ScheduledMessageSender {
    suspend fun send(context: Context, messageId: Long): Boolean {
        if (messageId <= 0) return false

        val database = AppDatabase.getInstance(context)
        val dao = database.messageDao()
        val item = dao.getScheduledMessage(messageId) ?: return false
        val message = item.message

        if (message.status != MessageStatus.Pending) return true

        val simRepository = SimRepository(context)
        if (!simRepository.isSubscriptionAvailable(message.subscriptionId)) {
            val nextRunAt = ScheduleCalculator.nextAfterCompleted(
                scheduleType = message.scheduleType,
                timeOfDayMinutes = message.timeOfDayMinutes,
                daysOfWeekMask = message.daysOfWeekMask
            )
            if (nextRunAt == null) {
                dao.updateScheduledStatus(message.id, MessageStatus.Failed, "Selected SIM is unavailable.")
            } else {
                dao.updateScheduledMessage(
                    message.copy(
                        nextRunAt = nextRunAt,
                        sentAt = System.currentTimeMillis(),
                        failureReason = "Selected SIM is unavailable."
                    )
                )
                enqueueSendWork(context, message.id, nextRunAt)
            }
            return true
        }

        val smsGateway = SmsGateway(context)
        var hasFailure = false
        item.recipients.forEach { recipient ->
            val result = smsGateway.sendSms(recipient.phoneNumber, message.messageBody, message.subscriptionId)
            if (!result.success) hasFailure = true

            dao.updateScheduledRecipient(
                recipient.copy(
                    sendStatus = if (result.success) MessageStatus.Sent else MessageStatus.Failed,
                    failureReason = result.failureReason
                )
            )
            dao.insertMessageLog(
                MessageLogEntity(
                    messageBody = message.messageBody,
                    recipientPhone = recipient.phoneNumber,
                    simSlot = message.simSlot,
                    subscriptionId = message.subscriptionId,
                    sendType = SendType.Scheduled,
                    status = if (result.success) MessageStatus.Sent else MessageStatus.Failed,
                    sentAt = if (result.success) System.currentTimeMillis() else null,
                    failureReason = result.failureReason
                )
            )
        }

        val nextRunAt = ScheduleCalculator.nextAfterCompleted(
            scheduleType = message.scheduleType,
            timeOfDayMinutes = message.timeOfDayMinutes,
            daysOfWeekMask = message.daysOfWeekMask
        )

        if (nextRunAt == null) {
            dao.updateScheduledMessage(
                message.copy(
                    status = if (hasFailure) MessageStatus.Failed else MessageStatus.Sent,
                    sentAt = System.currentTimeMillis(),
                    failureReason = if (hasFailure) "One or more recipients failed." else null
                )
            )
        } else {
            dao.updateScheduledMessage(
                message.copy(
                    status = MessageStatus.Pending,
                    nextRunAt = nextRunAt,
                    sentAt = System.currentTimeMillis(),
                    failureReason = if (hasFailure) "Last run had one or more failed recipients." else null
                )
            )
            enqueueSendWork(context, message.id, nextRunAt)
        }
        return true
    }
}
