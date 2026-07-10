# SMS Scheduler

SMS Scheduler is a Kotlin Android application for composing, sending, and scheduling SMS messages. The app supports contact selection, manual recipients, saved recipient groups, SIM selection, one-time schedules, daily schedules, and schedules for selected days of the week.

## Features

- Compose and send SMS messages immediately.
- Select recipients from device contacts.
- Add recipients manually by phone number.
- Create saved contact groups from selected recipients.
- Schedule messages for:
  - one exact date and time,
  - daily sending at a specific time,
  - selected weekdays at a specific time.
- Select the SIM/subscription used for sending where supported by the device.
- Track scheduled message status as `Pending`, `Sent`, `Failed`, or `Cancelled`.
- Store recent app-created message logs locally.
- Re-register pending scheduled work after device reboot.
- Show user-facing reminders for SMS permissions, SIM availability, and prepaid load.

## Tech Stack

- Language: Kotlin
- UI: Jetpack Compose with Material 3
- Architecture: MVVM-style ViewModel with repository classes
- Local storage: Room Database
- Scheduling: WorkManager
- SMS sending: Android `SmsManager`
- Contacts: Android Contacts Provider
- Minimum SDK: 24
- Target SDK: 36

## Main Screens

- Home: dashboard summary, quick action for a new message, and recent message logs.
- Compose: recipient search, manual recipient entry, message body, SIM selector, and schedule controls.
- Queue: scheduled message list with cancel and retry actions.
- Groups: save selected recipients as a group and reuse saved groups.
- Settings: request runtime permissions and view available SIM options.

## Required Permissions

The app declares these Android permissions:

- `READ_CONTACTS`: used to search and select contacts.
- `SEND_SMS`: required to send SMS directly from the app.
- `READ_PHONE_STATE`: used to identify available SIM subscriptions.
- `POST_NOTIFICATIONS`: used for notification support on newer Android versions.
- `RECEIVE_BOOT_COMPLETED`: used to restore pending schedules after device restart.

The app requests sensitive permissions at runtime. SMS and contact access are sensitive Android permissions, so Play Store distribution may require additional policy review or default SMS handler qualification depending on final release scope.

## Scheduling Behavior

The app stores each scheduled message with a `nextRunAt` timestamp and a schedule type:

- `Once`: sends one time at the selected date/time.
- `Daily`: sends every day at the selected time.
- `WeeklyDays`: sends only on the selected weekdays at the selected time.

After a recurring message is sent, the worker calculates the next run time and enqueues the schedule again.

Important note: this project currently uses WorkManager. WorkManager can run after the app is closed, but it is not guaranteed to fire exactly at the selected minute. Android battery optimization, Doze mode, manufacturer restrictions, or force-stopping the app can delay or prevent background work. For exact alarm behavior, the app should be upgraded to use AlarmManager exact alarms with the appropriate Android version handling.

## Project Structure

```text
app/src/main/java/com/example/scheduledmessage
├── MainActivity.kt              # Compose screens and navigation
├── MessengerViewModel.kt        # UI state and user actions
├── data/
│   ├── AppDatabase.kt           # Room database
│   ├── MessageDao.kt            # Room DAO
│   ├── MessageModels.kt         # Entities and enums
│   ├── MessageTypeConverters.kt # Room type converters
│   └── ScheduledMessageWithRecipients.kt
└── system/
    ├── BootCompletedReceiver.kt # Re-enqueues pending schedules after reboot
    ├── ContactsRepository.kt    # Contacts Provider access
    ├── MessageRepository.kt     # Message, group, and schedule operations
    ├── ScheduleCalculator.kt    # Daily/weekday next-run calculations
    ├── SimRepository.kt         # Active SIM/subscription lookup
    ├── SmsGateway.kt            # SmsManager sending wrapper
    └── SmsSendWorker.kt         # WorkManager SMS sending worker
```

## Setup and Run

1. Open the project folder in Android Studio:

```text
D:\OTHERS\PROJECTS\PROJECT\scheduledmessage
```

2. Sync Gradle.

3. Connect an Android device with USB debugging enabled.

4. Select the physical device in Android Studio.

5. Run the app.

6. In the app, open Settings and request the required permissions.

7. Test sending only on a real Android device with an active SIM. SMS sending will not work on a typical emulator without telephony support.

## External Device Debugging Checklist

- Enable Developer Options on the phone.
- Enable USB Debugging.
- Use a data-capable USB cable.
- Accept the USB debugging prompt on the phone.
- Confirm the device appears in Android Studio.
- If needed, verify with:

```powershell
adb devices
```

The expected status is:

```text
device
```

If the status is `unauthorized`, check the phone screen and allow USB debugging.

## Testing Scope

Recommended manual tests:

- Send an SMS to one manual phone number.
- Send an SMS to one contact from the contact picker.
- Send to multiple recipients.
- Create a group and use it as recipients.
- Schedule a one-time SMS.
- Schedule a daily SMS.
- Schedule an SMS for selected weekdays.
- Cancel a pending schedule.
- Retry a failed schedule.
- Deny Contacts permission and verify manual number entry still works.
- Deny SMS permission and verify the app shows an error.
- Test on single-SIM and dual-SIM devices.
- Reboot the phone and verify pending schedules are restored.

## Known Limitations

- WorkManager schedules may be delayed by Android battery optimization.
- Exact-to-the-minute scheduling is not guaranteed.
- SMS delivery reports are not fully implemented.
- The app does not check prepaid load balance.
- The app does not encrypt local message content yet.
- Device and manufacturer behavior may vary for dual-SIM APIs.
- If the app is force-stopped, Android may prevent scheduled background work from running.

## Future Improvements

- AlarmManager exact alarm support for stricter scheduled-send timing.
- Delivery report tracking with SMS sent/delivered broadcast receivers.
- Notification UI for sent/failed scheduled messages.
- Encrypted local storage for sensitive scheduled message content.
- Message templates.
- Recurring schedule management with pause/resume.
- CSV import for contacts or groups.
- App lock using PIN or biometrics.

## Demo Notes

For a clean presentation, demonstrate the flow in this order:

1. Open SMS Scheduler.
2. Request permissions from Settings.
3. Add a manual recipient or select a contact.
4. Write a short message.
5. Select a SIM.
6. Show the schedule modes: Once, Daily, and Days.
7. Save a scheduled message.
8. Open Queue to show the pending message.
9. Show Groups by saving selected recipients as a reusable group.

## Disclaimer

This app sends real SMS messages through the device SIM. Carrier charges may apply. Always test with consent and with numbers intended for development or demonstration.
