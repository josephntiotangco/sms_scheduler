package com.example.scheduledmessage.system

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import com.example.scheduledmessage.data.DeviceContact

class ContactsRepository(private val context: Context) {
    fun hasPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
    }

    //JT-2026/07/12 - hide contacts for blank search
    fun searchContacts(query: String): List<DeviceContact> {
        if (query.isBlank()) return emptyList()
        if (!hasPermission()) return emptyList()

        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
            ContactsContract.CommonDataKinds.Phone.NUMBER
        )
        val contacts = mutableListOf<DeviceContact>()

        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            projection,
            null,
            null,
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY} ASC"
        )?.use { cursor ->
            val idIndex = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
            val nameIndex = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY)
            val numberIndex = cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)
            val needle = query.trim().lowercase()

            while (cursor.moveToNext()) {
                val contact = DeviceContact(
                    id = cursor.getString(idIndex),
                    name = cursor.getString(nameIndex).orEmpty(),
                    phoneNumber = cursor.getString(numberIndex).orEmpty()
                )
                // val matches = needle.isBlank() ||
                //     contact.name.lowercase().contains(needle) ||
                //     contact.phoneNumber.contains(needle)
                //JT-2026/07/12 - match only typed searches
                val matches = contact.name.lowercase().contains(needle) ||
                    contact.phoneNumber.contains(needle)
                if (matches && contact.phoneNumber.isNotBlank()) {
                    contacts += contact
                }
            }
        }

        return contacts.distinctBy { it.phoneNumber.normalizedPhone() }.take(100)
    }
}

private fun String.normalizedPhone(): String = filter { it.isDigit() || it == '+' }
