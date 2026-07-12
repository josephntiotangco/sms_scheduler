package com.example.scheduledmessage.system

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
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

    //JT-2026/07/12 - clear message logs
    suspend fun clearMessageLogs() = dao.clearMessageLogs()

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

    //JT-2026/07/12 - require exact alarm permission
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
        //JT-2026/07/12 - block scheduling without exact alarms
        require(canScheduleExactSends(context)) { "Allow exact alarm access in Settings before scheduling messages." }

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

    //JT-2026/07/12 - cancel exact alarm schedules
    suspend fun cancelScheduledMessage(messageId: Long) {
        dao.updateScheduledStatus(messageId, MessageStatus.Cancelled, null)
        // WorkManager.getInstance(context).cancelUniqueWork(workName(messageId))
        //JT-2026/07/12 - cancel exact alarm and fallback work
        cancelSendWork(context, messageId)
    }

    suspend fun retryScheduledMessage(messageId: Long) {
        //JT-2026/07/12 - block retry without exact alarms
        require(canScheduleExactSends(context)) { "Allow exact alarm access in Settings before scheduling messages." }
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

//JT-2026/07/12 - prefer exact alarm scheduling
fun enqueueSendWork(context: Context, messageId: Long, nextRunAt: Long) {
    if (scheduleExactSendAlarm(context, messageId, nextRunAt)) {
        WorkManager.getInstance(context).cancelUniqueWork(workName(messageId))
        return
    }

    val delay = (nextRunAt - System.currentTimeMillis()).coerceAtLeast(0)
    /*
    val request = OneTimeWorkRequestBuilder<SmsSendWorker>()
        .setInitialDelay(delay, TimeUnit.MILLISECONDS)
        .setInputData(workDataOf(SmsSendWorker.KEY_MESSAGE_ID to messageId))
        .addTag(SmsSendWorker.TAG)
        .build()
     */
    //JT-2026/07/12 - keep workmanager fallback
    val request = OneTimeWorkRequestBuilder<SmsSendWorker>()
        .setInitialDelay(delay, TimeUnit.MILLISECONDS)
        .setInputData(workDataOf(SmsSendWorker.KEY_MESSAGE_ID to messageId))
        .addTag(SmsSendWorker.TAG)
        .build()

    /*
    WorkManager.getInstance(context).enqueueUniqueWork(
        workName(messageId),
        ExistingWorkPolicy.REPLACE,
        request
    )
     */
    //JT-2026/07/12 - replace delayed work fallback
    WorkManager.getInstance(context).enqueueUniqueWork(
        workName(messageId),
        ExistingWorkPolicy.REPLACE,
        request
    )
}

fun workName(messageId: Long): String = "scheduled-sms-$messageId"

//JT-2026/07/12 - cancel exact alarm and fallback work
fun cancelSendWork(context: Context, messageId: Long) {
    val alarmManager = context.getSystemService(AlarmManager::class.java)
    alarmManager?.cancel(sendAlarmPendingIntent(context, messageId))
    WorkManager.getInstance(context).cancelUniqueWork(workName(messageId))
}

//JT-2026/07/12 - add exact alarm scheduler
private fun scheduleExactSendAlarm(context: Context, messageId: Long, nextRunAt: Long): Boolean {
    val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return false
    if (!canScheduleExactSends(context)) return false

    val triggerAt = nextRunAt.coerceAtLeast(System.currentTimeMillis())
    return try {
        alarmManager.setExactAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            triggerAt,
            sendAlarmPendingIntent(context, messageId)
        )
        true
    } catch (_: SecurityException) {
        false
    }
}

//JT-2026/07/12 - add exact alarm permission check
private fun canUseExactAlarms(alarmManager: AlarmManager): Boolean {
    return Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
}

//JT-2026/07/12 - add send alarm pending intent
private fun sendAlarmPendingIntent(context: Context, messageId: Long): PendingIntent {
    val intent = Intent(context, ScheduledSmsAlarmReceiver::class.java).apply {
        putExtra(SmsSendWorker.KEY_MESSAGE_ID, messageId)
    }
    return PendingIntent.getBroadcast(
        context,
        messageId.toInt(),
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
}

//JT-2026/07/12 - expose exact alarm availability
fun canScheduleExactSends(context: Context): Boolean {
    val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return false
    return canUseExactAlarms(alarmManager)
}
