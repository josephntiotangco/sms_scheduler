package com.example.scheduledmessage.system

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import androidx.core.content.ContextCompat
import com.example.scheduledmessage.data.SimOption

class SimRepository(private val context: Context) {
    fun hasPhoneStatePermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun activeSims(): List<SimOption> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP_MR1) {
            return listOf(defaultSmsSim())
        }

        if (!hasPhoneStatePermission()) return listOf(defaultSmsSim())

        return try {
            val manager = context.getSystemService(SubscriptionManager::class.java)
            manager.activeSubscriptionInfoList.orEmpty()
                .sortedBy { it.simSlotIndex }
                .map {
                    SimOption(
                        subscriptionId = it.subscriptionId,
                        slotIndex = it.simSlotIndex,
                        label = "SIM ${it.simSlotIndex + 1} - ${it.displayName}"
                    )
                }
                .ifEmpty { listOf(defaultSmsSim()) }
        } catch (_: SecurityException) {
            listOf(defaultSmsSim())
        }
    }

    fun isSubscriptionAvailable(subscriptionId: Int): Boolean {
        if (subscriptionId == SmsManager.getDefaultSmsSubscriptionId()) return true
        return activeSims().any { it.subscriptionId == subscriptionId }
    }

    private fun defaultSmsSim(): SimOption {
        val subscriptionId = SmsManager.getDefaultSmsSubscriptionId()
        return SimOption(
            subscriptionId = subscriptionId,
            slotIndex = 0,
            label = "Default SMS SIM"
        )
    }
}
