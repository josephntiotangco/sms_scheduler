package com.example.scheduledmessage.system

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.scheduledmessage.data.AppDatabase
import com.example.scheduledmessage.data.MessageLogEntity
import com.example.scheduledmessage.data.MessageStatus
import com.example.scheduledmessage.data.SendType

class SmsSendWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val messageId = inputData.getLong(KEY_MESSAGE_ID, -1)
        if (messageId <= 0) return Result.failure()

        val database = AppDatabase.getInstance(applicationContext)
        val dao = database.messageDao()
        val item = dao.getScheduledMessage(messageId) ?: return Result.failure()
        val message = item.message

        if (message.status != MessageStatus.Pending) return Result.success()

        val simRepository = SimRepository(applicationContext)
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
                enqueueSendWork(applicationContext, message.id, nextRunAt)
            }
            return Result.success()
        }

        val smsGateway = SmsGateway(applicationContext)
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
            enqueueSendWork(applicationContext, message.id, nextRunAt)
        }
        return Result.success()
    }

    companion object {
        const val KEY_MESSAGE_ID = "message_id"
        const val TAG = "scheduled_sms_send"
    }
}
