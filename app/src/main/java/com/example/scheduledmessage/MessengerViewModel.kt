package com.example.scheduledmessage

import android.app.Application
import android.text.format.DateFormat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.scheduledmessage.data.AppDatabase
import com.example.scheduledmessage.data.DeviceContact
import com.example.scheduledmessage.data.MessageStatus
import com.example.scheduledmessage.data.ScheduleType
import com.example.scheduledmessage.data.SimOption
import com.example.scheduledmessage.system.ContactsRepository
import com.example.scheduledmessage.system.MessageRepository
import com.example.scheduledmessage.system.ScheduleCalculator
import com.example.scheduledmessage.system.SimRepository
import com.example.scheduledmessage.system.SmsGateway
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class MessengerViewModel(application: Application) : AndroidViewModel(application) {
    private val database = AppDatabase.getInstance(application)
    private val contactsRepository = ContactsRepository(application)
    private val simRepository = SimRepository(application)
    private val repository = MessageRepository(
        context = application,
        dao = database.messageDao(),
        smsGateway = SmsGateway(application)
    )

    val groups = repository.groups.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val scheduledMessages = repository.scheduledMessages.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val recentLogs = repository.recentLogs.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _contacts = MutableStateFlow<List<DeviceContact>>(emptyList())
    val contacts: StateFlow<List<DeviceContact>> = _contacts

    private val _selectedRecipients = MutableStateFlow<List<DeviceContact>>(emptyList())
    val selectedRecipients: StateFlow<List<DeviceContact>> = _selectedRecipients

    private val _sims = MutableStateFlow<List<SimOption>>(emptyList())
    val sims: StateFlow<List<SimOption>> = _sims

    private val _selectedSim = MutableStateFlow<SimOption?>(null)
    val selectedSim: StateFlow<SimOption?> = _selectedSim

    val messageBody = MutableStateFlow("")
    val contactQuery = MutableStateFlow("")
    val manualName = MutableStateFlow("")
    val manualNumber = MutableStateFlow("")
    val groupName = MutableStateFlow("")
    val scheduledDateTime = MutableStateFlow(defaultDateTimeText())
    val scheduleType = MutableStateFlow(ScheduleType.Once)
    val scheduleTime = MutableStateFlow(defaultTimeText())
    val selectedDaysMask = MutableStateFlow(ScheduleCalculator.MONDAY)
    val notice = MutableStateFlow("Please make sure the selected SIM has enough prepaid load.")

    init {
        refreshSims()
        searchContacts("")
    }

    fun refreshSims() {
        val options = simRepository.activeSims()
        _sims.value = options
        if (_selectedSim.value == null || options.none { it.subscriptionId == _selectedSim.value?.subscriptionId }) {
            _selectedSim.value = options.firstOrNull()
        }
    }

    fun selectSim(sim: SimOption) {
        _selectedSim.value = sim
    }

    fun searchContacts(query: String) {
        contactQuery.value = query
        viewModelScope.launch(Dispatchers.IO) {
            _contacts.value = contactsRepository.searchContacts(query)
        }
    }

    fun addRecipient(contact: DeviceContact) {
        val normalized = contact.phoneNumber.normalizedPhone()
        if (normalized.isBlank()) return
        if (_selectedRecipients.value.none { it.phoneNumber.normalizedPhone() == normalized }) {
            _selectedRecipients.value += contact
        }
    }

    fun addManualRecipient() {
        val number = manualNumber.value.trim()
        if (number.isBlank()) {
            notice.value = "Enter a phone number first."
            return
        }
        addRecipient(
            DeviceContact(
                id = "manual-$number",
                name = manualName.value.ifBlank { number },
                phoneNumber = number
            )
        )
        manualName.value = ""
        manualNumber.value = ""
    }

    fun removeRecipient(contact: DeviceContact) {
        _selectedRecipients.value = _selectedRecipients.value.filterNot {
            it.phoneNumber.normalizedPhone() == contact.phoneNumber.normalizedPhone()
        }
    }

    fun clearDraft() {
        messageBody.value = ""
        _selectedRecipients.value = emptyList()
        scheduledDateTime.value = defaultDateTimeText()
        scheduleType.value = ScheduleType.Once
        scheduleTime.value = defaultTimeText()
        selectedDaysMask.value = ScheduleCalculator.MONDAY
    }

    fun createGroupFromSelection() {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                repository.createGroup(groupName.value, _selectedRecipients.value)
            }.onSuccess {
                groupName.value = ""
                notice.value = "Group saved."
            }.onFailure {
                notice.value = it.message ?: "Unable to save group."
            }
        }
    }

    fun addGroupRecipients(groupId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            val members = repository.observeGroupMembers(groupId).first()
            members.forEach {
                addRecipient(
                    DeviceContact(
                        id = it.contactId ?: "group-${it.id}",
                        name = it.contactName,
                        phoneNumber = it.phoneNumber
                    )
                )
            }
            notice.value = "Group recipients added."
        }
    }

    fun deleteGroup(groupId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteGroup(groupId)
            notice.value = "Group deleted."
        }
    }

    fun sendNow() {
        val sim = _selectedSim.value
        if (sim == null) {
            notice.value = "No SIM option is available."
            return
        }

        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                repository.sendNow(messageBody.value, _selectedRecipients.value, sim)
            }.onSuccess { results ->
                val failed = results.count { !it.success }
                notice.value = if (failed == 0) "Message sent." else "$failed recipient(s) failed."
                if (failed == 0) clearDraft()
            }.onFailure {
                notice.value = it.message ?: "Unable to send message."
            }
        }
    }

    fun scheduleMessage() {
        val sim = _selectedSim.value
        if (sim == null) {
            notice.value = "No SIM option is available."
            return
        }

        val parsedOnceAt = parseDateTime(scheduledDateTime.value)
        val parsedTime = parseTimeOfDay(scheduleTime.value)
        val currentScheduleType = scheduleType.value

        if (currentScheduleType == ScheduleType.Once && parsedOnceAt == null) {
            notice.value = "Use date/time format yyyy-MM-dd HH:mm."
            return
        }
        if (currentScheduleType != ScheduleType.Once && parsedTime == null) {
            notice.value = "Use time format HH:mm."
            return
        }

        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                repository.scheduleMessage(
                    body = messageBody.value,
                    recipients = _selectedRecipients.value,
                    scheduledAt = parsedOnceAt ?: System.currentTimeMillis(),
                    scheduleType = currentScheduleType,
                    timeOfDayMinutes = parsedTime ?: minutesFromMillis(parsedOnceAt ?: System.currentTimeMillis()),
                    daysOfWeekMask = selectedDaysMask.value,
                    sim = sim
                )
            }.onSuccess {
                notice.value = "Message scheduled."
                clearDraft()
            }.onFailure {
                notice.value = it.message ?: "Unable to schedule message."
            }
        }
    }

    fun cancelScheduled(messageId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.cancelScheduledMessage(messageId)
            notice.value = "Scheduled message cancelled."
        }
    }

    fun retryScheduled(messageId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.retryScheduledMessage(messageId)
            notice.value = "Retry queued."
        }
    }

    fun statusText(status: MessageStatus): String = status.name

    fun setScheduleType(type: ScheduleType) {
        scheduleType.value = type
    }

    fun toggleDay(dayBit: Int) {
        val next = selectedDaysMask.value xor dayBit
        selectedDaysMask.value = next
    }

    fun recurrenceLabel(type: ScheduleType, timeText: String, mask: Int): String {
        return when (type) {
            ScheduleType.Once -> "Once at ${scheduledDateTime.value}"
            ScheduleType.Daily -> "Daily at $timeText"
            ScheduleType.WeeklyDays -> "${ScheduleCalculator.dayMaskLabel(mask)} at $timeText"
        }
    }

    fun formatTime(millis: Long?): String {
        if (millis == null) return "-"
        return DateFormat.format("MMM d, yyyy h:mm a", millis).toString()
    }

    private fun parseDateTime(text: String): Long? {
        return runCatching {
            SimpleDateFormat(DATE_PATTERN, Locale.getDefault()).parse(text.trim())?.time
        }.getOrNull()
    }

    private fun parseTimeOfDay(text: String): Int? {
        val parts = text.trim().split(":")
        if (parts.size != 2) return null
        val hour = parts[0].toIntOrNull() ?: return null
        val minute = parts[1].toIntOrNull() ?: return null
        if (hour !in 0..23 || minute !in 0..59) return null
        return ScheduleCalculator.minutesFromHourMinute(hour, minute)
    }

    private fun defaultTimeText(): String {
        val calendar = Calendar.getInstance().apply {
            add(Calendar.HOUR_OF_DAY, 1)
            set(Calendar.MINUTE, 0)
        }
        return SimpleDateFormat(TIME_PATTERN, Locale.getDefault()).format(calendar.time)
    }

    private fun minutesFromMillis(millis: Long): Int {
        val calendar = Calendar.getInstance().apply { timeInMillis = millis }
        return ScheduleCalculator.minutesFromHourMinute(
            hour = calendar.get(Calendar.HOUR_OF_DAY),
            minute = calendar.get(Calendar.MINUTE)
        )
    }

    private fun defaultDateTimeText(): String {
        val calendar = Calendar.getInstance().apply {
            add(Calendar.HOUR_OF_DAY, 1)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return SimpleDateFormat(DATE_PATTERN, Locale.getDefault()).format(calendar.time)
    }

    private fun String.normalizedPhone(): String = filter { it.isDigit() || it == '+' }

    companion object {
        private const val DATE_PATTERN = "yyyy-MM-dd HH:mm"
        private const val TIME_PATTERN = "HH:mm"
    }
}
