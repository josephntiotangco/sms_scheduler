package com.example.scheduledmessage.system

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import androidx.core.content.ContextCompat

data class SmsSendResult(
    val success: Boolean,
    val failureReason: String? = null
)

class SmsGateway(private val context: Context) {
    fun hasSendSmsPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.SEND_SMS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun sendSms(phoneNumber: String, body: String, subscriptionId: Int): SmsSendResult {
        if (!hasSendSmsPermission()) {
            return SmsSendResult(false, "SEND_SMS permission is not granted.")
        }
        if (phoneNumber.isBlank()) {
            return SmsSendResult(false, "Recipient phone number is empty.")
        }
        if (body.isBlank()) {
            return SmsSendResult(false, "Message body is empty.")
        }

        return try {
            val smsManager = if (subscriptionId == SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
                SmsManager.getDefault()
            } else {
                SmsManager.getSmsManagerForSubscriptionId(subscriptionId)
            }
            val parts = smsManager.divideMessage(body)
            if (parts.size > 1) {
                smsManager.sendMultipartTextMessage(phoneNumber, null, parts, null, null)
            } else {
                smsManager.sendTextMessage(phoneNumber, null, body, null, null)
            }
            SmsSendResult(true)
        } catch (error: Exception) {
            SmsSendResult(false, error.message ?: "SMS send failed.")
        }
    }
}
