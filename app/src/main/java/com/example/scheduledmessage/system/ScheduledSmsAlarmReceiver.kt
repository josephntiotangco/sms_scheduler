package com.example.scheduledmessage.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

//JT-2026/07/12 - add exact alarm receiver
class ScheduledSmsAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val messageId = intent.getLongExtra(SmsSendWorker.KEY_MESSAGE_ID, -1)
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                ScheduledMessageSender.send(context.applicationContext, messageId)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
