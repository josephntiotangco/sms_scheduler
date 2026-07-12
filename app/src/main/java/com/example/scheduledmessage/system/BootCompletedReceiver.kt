package com.example.scheduledmessage.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.scheduledmessage.data.AppDatabase
import com.example.scheduledmessage.data.MessageStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootCompletedReceiver : BroadcastReceiver() {
    //JT-2026/07/12 - restore overdue schedules on boot
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val dao = AppDatabase.getInstance(context).messageDao()
                // dao.getPendingScheduledMessages(MessageStatus.Pending, System.currentTimeMillis()).forEach { item ->
                //JT-2026/07/12 - restore all pending messages
                dao.getPendingScheduledMessages(MessageStatus.Pending).forEach { item ->
                    enqueueSendWork(context, item.message.id, item.message.nextRunAt)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
