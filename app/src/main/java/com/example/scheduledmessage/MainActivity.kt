package com.example.scheduledmessage

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.Divider
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.scheduledmessage.data.DeviceContact
import com.example.scheduledmessage.data.MessageLogEntity
import com.example.scheduledmessage.data.MessageStatus
import com.example.scheduledmessage.data.ScheduleType
import com.example.scheduledmessage.data.ScheduledMessageWithRecipients
import com.example.scheduledmessage.data.SimOption
import com.example.scheduledmessage.system.ScheduleCalculator
import com.example.scheduledmessage.ui.theme.ScheduledmessageTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ScheduledmessageTheme {
                MessengerApp()
            }
        }
    }
}

private enum class AppTab(val label: String) {
    Home("Home"),
    Compose("New"),
    Scheduled("Queue"),
    // Groups("Groups"),
    Settings("Settings")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessengerApp(viewModel: MessengerViewModel = viewModel()) {
    var selectedTab by remember { mutableStateOf(AppTab.Home) }
    val notice by viewModel.notice.collectAsState()

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        text = "SMS Scheduler",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            )
        },
        bottomBar = {
            NavigationBar {
                AppTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        label = {
                            Text(
                                text = tab.label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelSmall
                            )
                        },
                        icon = {
                            Icon(
                                painter = painterResource(tab.iconResId()),
                                contentDescription = tab.label
                            )
                        }
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            NoticeCard(notice)
            when (selectedTab) {
                AppTab.Home -> HomeScreen(viewModel, onCompose = { selectedTab = AppTab.Compose })
                AppTab.Compose -> ComposeScreen(viewModel)
                AppTab.Scheduled -> ScheduledScreen(viewModel)
                // AppTab.Groups -> GroupsScreen(viewModel)
                AppTab.Settings -> SettingsScreen(viewModel)
            }
        }
    }
}

private fun AppTab.iconResId(): Int {
    return when (this) {
        AppTab.Home -> R.drawable.ic_nav_home
        AppTab.Compose -> R.drawable.ic_nav_compose
        AppTab.Scheduled -> R.drawable.ic_nav_queue
        // AppTab.Groups -> R.drawable.ic_nav_groups
        AppTab.Settings -> R.drawable.ic_nav_settings
    }
}

@Composable
private fun NoticeCard(text: String) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(12.dp),
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

@Composable
private fun HomeScreen(viewModel: MessengerViewModel, onCompose: () -> Unit) {
    val scheduled by viewModel.scheduledMessages.collectAsState()
    val logs by viewModel.recentLogs.collectAsState()

    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onCompose) { Text("New Message") }
                OutlinedButton(onClick = viewModel::refreshSims) { Text("Refresh SIMs") }
            }
        }
        item {
            SectionTitle("Dashboard")
            Text("Pending: ${scheduled.count { it.message.status == MessageStatus.Pending }}")
            Text("Failed: ${scheduled.count { it.message.status == MessageStatus.Failed }}")
            Text("Recent logs: ${logs.size}")
        }
        item {
            // SectionTitle("Recent App Message History")
            //JT-2026/07/12 - add clear logs action
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Recent App Message History",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                if (logs.isNotEmpty()) {
                    OutlinedButton(onClick = viewModel::clearLogs) {
                        Text("Clear Logs")
                    }
                }
            }
        }
        if (logs.isEmpty()) {
            item { Text("No app-created message logs yet.") }
        } else {
            items(logs) { log ->
                LogCard(log, viewModel)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ComposeScreen(viewModel: MessengerViewModel) {
    val contacts by viewModel.contacts.collectAsState()
    val groups by viewModel.groups.collectAsState()
    val selectedRecipients by viewModel.selectedRecipients.collectAsState()
    val sims by viewModel.sims.collectAsState()
    val selectedSim by viewModel.selectedSim.collectAsState()
    val body by viewModel.messageBody.collectAsState()
    val query by viewModel.contactQuery.collectAsState()
    val manualName by viewModel.manualName.collectAsState()
    val manualNumber by viewModel.manualNumber.collectAsState()
    val groupName by viewModel.groupName.collectAsState()
    val scheduledText by viewModel.scheduledDateTime.collectAsState()
    val scheduleType by viewModel.scheduleType.collectAsState()
    val scheduleTime by viewModel.scheduleTime.collectAsState()
    val selectedDaysMask by viewModel.selectedDaysMask.collectAsState()

    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { SectionTitle("Recipients") }
        item {
            OutlinedTextField(
                value = query,
                onValueChange = viewModel::searchContacts,
                label = { Text("Search contacts") },
                modifier = Modifier.fillMaxWidth()
            )
        }
        items(contacts.take(8)) { contact ->
            ContactRow(contact = contact, actionLabel = "Add", onClick = { viewModel.addRecipient(contact) })
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = manualName,
                    onValueChange = { viewModel.manualName.value = it },
                    label = { Text("Name") },
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = manualNumber,
                    onValueChange = { viewModel.manualNumber.value = it },
                    label = { Text("Phone") },
                    modifier = Modifier.weight(1f)
                )
            }
        }
        item {
            OutlinedButton(onClick = viewModel::addManualRecipient) {
                Text("Add Manual Number")
            }
        }
        item {
            SelectedRecipients(
                recipients = selectedRecipients,
                onRemove = viewModel::removeRecipient
            )
        }
        item {
            ComposeGroupsSection(
                groups = groups,
                groupName = groupName,
                selectedCount = selectedRecipients.size,
                viewModel = viewModel
            )
        }
        item { Divider() }
        item {
            OutlinedTextField(
                value = body,
                onValueChange = { viewModel.messageBody.value = it },
                label = { Text("Message") },
                minLines = 5,
                modifier = Modifier.fillMaxWidth()
            )
            if (body.length > 160) {
                Text(
                    text = "Message may use multiple SMS segments.",
                    color = MaterialTheme.colorScheme.tertiary
                )
            }
        }
        item {
            SimDropdown(
                sims = sims,
                selectedSim = selectedSim,
                onSelected = viewModel::selectSim
            )
        }
        item {
            ScheduleControls(
                scheduleType = scheduleType,
                scheduledText = scheduledText,
                scheduleTime = scheduleTime,
                selectedDaysMask = selectedDaysMask,
                viewModel = viewModel
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = viewModel::sendNow) { Text("Send Now") }
                OutlinedButton(onClick = viewModel::scheduleMessage) { Text("Schedule") }
                TextButton(onClick = viewModel::clearDraft) { Text("Clear") }
            }
        }
    }
}

@Composable
private fun ScheduleControls(
    scheduleType: ScheduleType,
    scheduledText: String,
    scheduleTime: String,
    selectedDaysMask: Int,
    viewModel: MessengerViewModel
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionTitle("Schedule")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ScheduleType.entries.forEach { type ->
                val label = when (type) {
                    ScheduleType.Once -> "Once"
                    ScheduleType.Daily -> "Daily"
                    ScheduleType.WeeklyDays -> "Days"
                }
                if (scheduleType == type) {
                    Button(onClick = { viewModel.setScheduleType(type) }) { Text(label) }
                } else {
                    OutlinedButton(onClick = { viewModel.setScheduleType(type) }) { Text(label) }
                }
            }
        }

        if (scheduleType == ScheduleType.Once) {
            OutlinedTextField(
                value = scheduledText,
                onValueChange = { viewModel.scheduledDateTime.value = it },
                label = { Text("Exact date/time: yyyy-MM-dd HH:mm") },
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            OutlinedTextField(
                value = scheduleTime,
                onValueChange = { viewModel.scheduleTime.value = it },
                label = { Text("Time: HH:mm") },
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (scheduleType == ScheduleType.WeeklyDays) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Send on")
                ScheduleCalculator.weekdays.chunked(4).forEach { rowDays ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        rowDays.forEach { (label, bit) ->
                            val selected = selectedDaysMask and bit != 0
                            if (selected) {
                                Button(onClick = { viewModel.toggleDay(bit) }) { Text(label) }
                            } else {
                                OutlinedButton(onClick = { viewModel.toggleDay(bit) }) { Text(label) }
                            }
                        }
                    }
                }
            }
        }

        Text(
            text = viewModel.recurrenceLabel(scheduleType, scheduleTime, selectedDaysMask),
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
private fun ScheduledScreen(viewModel: MessengerViewModel) {
    val scheduled by viewModel.scheduledMessages.collectAsState()

    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { SectionTitle("Scheduled Messages") }
        if (scheduled.isEmpty()) {
            item { Text("No scheduled messages yet.") }
        } else {
            items(scheduled) { item ->
                ScheduledCard(item, viewModel)
            }
        }
    }
}

@Composable
private fun GroupsScreen(viewModel: MessengerViewModel) {
    val groups by viewModel.groups.collectAsState()
    val selectedRecipients by viewModel.selectedRecipients.collectAsState()
    val groupName by viewModel.groupName.collectAsState()

    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { SectionTitle("Create Group From Selected Recipients") }
        item {
            OutlinedTextField(
                value = groupName,
                onValueChange = { viewModel.groupName.value = it },
                label = { Text("Group name") },
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            Text("${selectedRecipients.size} selected recipient(s)")
            Button(onClick = viewModel::createGroupFromSelection) { Text("Save Group") }
        }
        item { SectionTitle("Saved Groups") }
        if (groups.isEmpty()) {
            item { Text("No groups yet. Add recipients in Compose, then save them here.") }
        } else {
            items(groups) { group ->
                Card {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(group.groupName, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { viewModel.addGroupRecipients(group.id) }) {
                                Text("Use Group")
                            }
                            OutlinedButton(onClick = { viewModel.deleteGroup(group.id) }) {
                                Text("Delete")
                            }
                        }
                    }
                }
            }
        }
    }
}

//JT-2026/07/12 - add exact alarm settings prompt
@Composable
private fun SettingsScreen(viewModel: MessengerViewModel) {
    val sims by viewModel.sims.collectAsState()
    val exactAlarmAllowed by viewModel.exactAlarmAllowed.collectAsState()
    val missingRuntimePermissions by viewModel.missingRuntimePermissions.collectAsState()
    val context = LocalContext.current
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
        // onResult = { viewModel.refreshPermissionState() }
        //JT-2026/07/12 - refresh app data after permissions
        onResult = {
            viewModel.refreshPermissionState()
            viewModel.refreshSims()
            viewModel.searchContacts("")
        }
    )
    //JT-2026/07/12 - refresh exact alarm setting result
    val exactAlarmSettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
        // onResult = { viewModel.refreshExactAlarmPermission() }
        //JT-2026/07/12 - refresh all permission state
        onResult = { viewModel.refreshPermissionState() }
    )
    //JT-2026/07/12 - refresh app settings result
    val appSettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
        onResult = {
            viewModel.refreshPermissionState()
            viewModel.refreshSims()
            viewModel.searchContacts("")
        }
    )

    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { SectionTitle("Permissions") }
        item {
            Text("SMS, Contacts, Phone State, and Notifications are requested only for app features that need them.")
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (missingRuntimePermissions.isEmpty()) {
                    "App permissions are enabled."
                } else {
                    "Missing app permissions: ${missingRuntimePermissions.joinToString(", ")}"
                }
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = {
                    permissionLauncher.launch(viewModel.requiredRuntimePermissions())
                }
            ) {
                Text("Request Permissions")
            }
            if (missingRuntimePermissions.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        appSettingsLauncher.launch(appSettingsIntent(context))
                    }
                ) {
                    Text("Open App Settings")
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (exactAlarmAllowed) {
                    "Exact alarm access is enabled for scheduled messages."
                } else {
                    "Exact alarm access is required before scheduling messages."
                }
            )
            if (!exactAlarmAllowed) {
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        exactAlarmSettingsLauncher.launch(exactAlarmSettingsIntent(context))
                    }
                ) {
                    Text("Open Alarm Settings")
                }
            }
        }
        item { SectionTitle("SIM Options") }
        items(sims) { sim ->
            Text("${sim.label} (subscription ${sim.subscriptionId})")
        }
        item {
            Text("If only one SIM is available, the app uses the default SMS SIM. Always confirm prepaid load before sending.")
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold
    )
}

@Composable
private fun ContactRow(contact: DeviceContact, actionLabel: String, onClick: () -> Unit) {
    Card {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(contact.name.ifBlank { "Unknown" }, fontWeight = FontWeight.Bold)
                Text(contact.phoneNumber, style = MaterialTheme.typography.bodySmall)
            }
            TextButton(onClick = onClick) { Text(actionLabel) }
        }
    }
}

@Composable
private fun SelectedRecipients(recipients: List<DeviceContact>, onRemove: (DeviceContact) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Selected: ${recipients.size}")
        recipients.forEach { contact ->
            AssistChip(
                onClick = { onRemove(contact) },
                label = { Text("${contact.name.ifBlank { contact.phoneNumber }} - tap to remove") }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SimDropdown(
    sims: List<SimOption>,
    selectedSim: SimOption?,
    onSelected: (SimOption) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = !expanded }
    ) {
        OutlinedTextField(
            value = selectedSim?.label ?: "No SIM detected",
            onValueChange = {},
            readOnly = true,
            label = { Text("SIM") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .menuAnchor()
                .fillMaxWidth()
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            sims.forEach { sim ->
                DropdownMenuItem(
                    text = { Text(sim.label) },
                    onClick = {
                        onSelected(sim)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun ScheduledCard(item: ScheduledMessageWithRecipients, viewModel: MessengerViewModel) {
    Card {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(viewModel.statusText(item.message.status), fontWeight = FontWeight.Bold)
            Text(item.message.messageBody, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Text("Schedule: ${scheduleSummary(item, viewModel)}")
            Text("Next run: ${viewModel.formatTime(item.message.nextRunAt)}")
            Text("Recipients: ${item.recipients.size}")
            item.message.failureReason?.let { Text("Reason: $it") }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (item.message.status == MessageStatus.Pending) {
                    OutlinedButton(onClick = { viewModel.cancelScheduled(item.message.id) }) {
                        Text("Cancel")
                    }
                }
                if (item.message.status == MessageStatus.Failed) {
                    Button(onClick = { viewModel.retryScheduled(item.message.id) }) {
                        Text("Retry")
                    }
                }
            }
        }
    }
}

private fun scheduleSummary(item: ScheduledMessageWithRecipients, viewModel: MessengerViewModel): String {
    return when (item.message.scheduleType) {
        ScheduleType.Once -> "Once at ${viewModel.formatTime(item.message.scheduledAt)}"
        ScheduleType.Daily -> "Daily"
        ScheduleType.WeeklyDays -> ScheduleCalculator.dayMaskLabel(item.message.daysOfWeekMask)
    }
}

@Composable
private fun LogCard(log: MessageLogEntity, viewModel: MessengerViewModel) {
    Card {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text("${log.status.name} to ${log.recipientPhone}", fontWeight = FontWeight.Bold)
            Text(log.messageBody, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text("${log.sendType.name} - ${viewModel.formatTime(log.createdAt)}")
            log.failureReason?.let { Text("Reason: $it") }
        }
    }
}

@Preview(showBackground = true)
@Composable
fun MessengerPreview() {
    ScheduledmessageTheme {
        NoticeCard("Please make sure the selected SIM has enough prepaid load.")
    }
}

//JT-2026/07/12 - add groups to compose screen
@Composable
private fun ComposeGroupsSection(
    groups: List<com.example.scheduledmessage.data.ContactGroupEntity>,
    groupName: String,
    selectedCount: Int,
    viewModel: MessengerViewModel
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle("Groups")
        OutlinedTextField(
            value = groupName,
            onValueChange = { viewModel.groupName.value = it },
            label = { Text("Save selected as group") },
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("$selectedCount selected recipient(s)", modifier = Modifier.weight(1f))
            Button(onClick = viewModel::createGroupFromSelection) {
                Text("Save Group")
            }
        }
        if (groups.isEmpty()) {
            Text("No saved groups yet.")
        } else {
            groups.forEach { group ->
                Card {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(group.groupName, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { viewModel.addGroupRecipients(group.id) }) {
                                Text("Use")
                            }
                            OutlinedButton(onClick = { viewModel.deleteGroup(group.id) }) {
                                Text("Delete")
                            }
                        }
                    }
                }
            }
        }
    }
}

//JT-2026/07/12 - create exact alarm settings intent
private fun exactAlarmSettingsIntent(context: Context): Intent {
    return Intent(
        Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
        Uri.parse("package:${context.packageName}")
    )
}

//JT-2026/07/12 - create app settings intent
private fun appSettingsIntent(context: Context): Intent {
    return Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.parse("package:${context.packageName}")
    )
}
