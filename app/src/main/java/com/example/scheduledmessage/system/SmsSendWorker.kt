package com.example.scheduledmessage.system

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
// import com.example.scheduledmessage.data.AppDatabase
// import com.example.scheduledmessage.data.MessageLogEntity
// import com.example.scheduledmessage.data.MessageStatus
// import com.example.scheduledmessage.data.SendType

class SmsSendWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    //JT-2026/07/12 - use shared scheduled sender
    override suspend fun doWork(): Result {
        val messageId = inputData.getLong(KEY_MESSAGE_ID, -1)
        /*
        Old inline send implementation handled database lookup, SIM validation, SMS sending,
        message logging, and recurring schedule updates directly inside this worker.
        It was moved to ScheduledMessageSender so exact alarms and WorkManager use
        the same execution path.
         */
        //JT-2026/07/12 - use shared scheduled sender
        return if (ScheduledMessageSender.send(applicationContext, messageId)) {
            Result.success()
        } else {
            Result.failure()
        }
    }

    companion object {
        const val KEY_MESSAGE_ID = "message_id"
        const val TAG = "scheduled_sms_send"
    }
}
