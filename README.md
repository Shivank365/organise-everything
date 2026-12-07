# Organise Everything

A single-user Android app, written in Java, that reads bank SMS on the device and
turns them into an expense list, alongside today's calendar meetings and a to-do
list. It runs on one phone, is installed by sideloading, and has no server.

## Everything stays on the phone

- **No `INTERNET` permission is declared.** The app cannot make a network call,
  by accident or otherwise, and no dependency can quietly phone home. It takes
  about ten seconds to verify in `app/src/main/AndroidManifest.xml`.
- **`android:allowBackup="false"`.** Android's Auto Backup would otherwise copy
  the database to Google Drive. That upload is performed by the system rather
  than by this process, so it would happen even without `INTERNET`.
- No backend, no cloud sync, no analytics, no crash reporting.
- OTP messages are discarded without being stored at all, bodies included.
- **No real data is in this repository.** No message, amount, account number,
  balance or counterparty name. Test fixtures keep the structure of real bank
  messages and regenerate every value. Screenshots come from demo-data mode.

## Permissions

| Permission | Why |
| --- | --- |
| `READ_SMS` | Reads bank transaction alerts. The query is scoped by date in the `ContentResolver` selection, so nothing older than the last scan is ever touched. |
| `READ_CALENDAR` | Reads today's events for the Today tab, fresh on each visit. Read-only: nothing is written to the calendar, and no event is stored in this app's database. Requested from the Today tab, so the other tabs work without it. |

That is the complete list.

## Build

```
./gradlew assembleDebug
./gradlew test
```

Unit tests run on the JVM under Robolectric, so `./gradlew test` covers the data
layer rather than silently skipping it.

## Running it on a phone

Two device-side steps that no amount of code can replace:

1. **Restricted Settings.** A sideloaded app that is not the default SMS handler
   is blocked from SMS permissions until the restriction is lifted by hand:
   App Info, three-dot menu, "Allow restricted settings".
2. **Battery management.** Samsung's One UI puts unused apps to sleep, and a
   sideloaded app with no usage history is a prime target. Add the app to
   "Never sleeping apps" and exclude it from battery optimisation, or the
   periodic scan will not run on schedule.

Debug builds install two extra launcher icons, both absent from release builds:

- **OE Spike** checks whether this device will grant `READ_SMS` at all, and
  reports why if it will not.
- **OE Paste** is the test harness. Paste a sender header and a message body
  and it reports what the filter decides and why, what the parsers extract,
  and whether the sender is trusted. An unrecognised sender can be added to
  the registry with one tap. Nothing pasted into it is stored.

## Licence

MIT.
