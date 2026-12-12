# Organise Everything

A single-user Android app, written in Java, that reads bank SMS on the device and
turns them into an expense list, alongside today's calendar meetings and a to-do
list. It runs on one phone, is installed by sideloading, and has no server.

## What it looks like

| Expenses | Today | To-do |
| --- | --- | --- |
| ![The expenses tab](docs/screenshots/expenses.png) | ![The today tab](docs/screenshots/today.png) | ![The to-do tab](docs/screenshots/todo.png) |

Every figure in those three screenshots is invented. They were taken from the
debug-only demo mode described below, on an emulator, against a database that
has never seen a real message. The struck-through row in the first one is a
credit-card bill payment: stored, shown, and deliberately left out of the
month's total.

## Everything stays on the phone

- **No `INTERNET` permission is declared.** The app cannot make a network call,
  by accident or otherwise, and no dependency can quietly phone home. It takes
  about ten seconds to verify in `app/src/main/AndroidManifest.xml`.
- **`android:allowBackup="false"`.** Android's Auto Backup would otherwise copy
  the database to Google Drive. That upload is performed by the system rather
  than by this process, so it would happen even without `INTERNET`.
- No backend, no cloud sync, no analytics, no crash reporting.
- OTP messages are discarded without being stored at all, bodies included. On
  Android 17 they do not even arrive: the SMS provider withholds an
  OTP-classified message from an app that holds `READ_SMS` without being the
  default SMS handler. Verified on a device, not assumed. The app's own OTP
  rules stay as a second line of defence for older releases and for the
  classifier's misses.
- **No real data is in this repository.** No message, amount, account number,
  balance or counterparty name. Test fixtures keep the structure of real bank
  messages and regenerate every value. Screenshots come from demo-data mode.

## Permissions

| Permission | Why |
| --- | --- |
| `READ_SMS` | Reads bank transaction alerts. The query is scoped by date in the `ContentResolver` selection and clamped so that nothing older than the moment the app was installed is ever read. There is no backfill, and no broadcast receiver: the inbox is read, never intercepted. |
| `READ_CALENDAR` | Reads today's events for the Today tab, fresh on each visit. Read-only: nothing is written to the calendar, and no event is stored in this app's database. Requested from the Today tab, so the other tabs work without it. |

Those are the two the app asks for, and the only two it asks the user about.

Adding WorkManager for the periodic scan merged four more into the manifest
from the library's own, which is worth listing rather than letting someone
discover them in the APK:

| Merged in | What it is for |
| --- | --- |
| `ACCESS_NETWORK_STATE` | WorkManager's constraint trackers read connectivity state at startup. This job declares no network constraint and the tracker is the only thing that uses it. |
| `WAKE_LOCK` | Held by WorkManager while a job runs, so the scan is not cut off halfway. |
| `RECEIVE_BOOT_COMPLETED` | How the schedule survives a reboot. Genuinely needed here. |
| `FOREGROUND_SERVICE` | For expedited work. This app never requests any. |

**None of them can send anything anywhere.** `INTERNET` is still not declared
— verified against the built release APK, not assumed — and without it no
network call can be made whatever else is in the manifest.
`ACCESS_NETWORK_STATE` is read-only: it reports whether a network exists, it
does not grant use of one.

Trimming the two that are unused is possible with a manifest `node="remove"`,
but WorkManager constructs its network tracker eagerly whether or not any job
constrains on it, so removing `ACCESS_NETWORK_STATE` risks a crash at startup.
That change needs verifying on a device before it is made, and has not been.

## How a message becomes an expense

1. **Scan.** Every time the Expenses tab resumes, the inbox is read forward
   from a watermark. The first ever run only sets the watermark and reads
   nothing, so no message that predates the install is ever looked at. Each
   scan re-reads a six-hour overlap, clamped so it can never cross that
   install-time floor — the `date` column is the time the network says a
   message was sent, which is not the order rows are inserted in, and a message
   was observed on a device appearing with a date behind a watermark the
   scanner had already passed.
2. **Filter.** Three outcomes. Discard stores nothing at all. Review stores the
   message to be looked at by hand. Accept goes on to the parsers.
3. **Parse.** The sender's entity code picks the parsers to try, and the first
   one that recognises the body wins. Amounts are read as paise in a `long`;
   the transaction amount is anchored on the bank's verb, so a running balance
   or an available limit is never booked as an expense.
4. **Classify.** Money moving between the user's own accounts is not spending.
   See below.
5. **Store.** A message that no parser understands lands in review rather than
   being lost. The row's key is the UPI reference where there is one, which is
   stable where a timestamp is not, mixed with the bank and the direction so
   that both legs of an internal transfer survive as two rows.

Re-scanning is therefore free: the same window read twice stores nothing twice.

### The parser families

| Family | Sender | What it claims |
| --- | --- | --- |
| `AXIS_ACCOUNT` | `AXISBK` | Account debits and credits. Refuses any body naming a card. |
| `AXIS_CARD` | `AXISBK` | Card spends. Requires a card marker, so the two can share one sender. |
| `CANARA` | `CANBNK` | Account debits written `Dr.` and credits spelt out. |
| `HDFC_CARD` | `HDFCBK` | Card spends. |
| `HSBC_CARD` | `HSBCIN` | Card spends. |

Two senders need explaining. Axis sends account and card alerts under the same
entity code, so that split is made on the body and not on the sender — the card
parser demands a card marker and the account parser refuses one, which makes
them mutually exclusive by construction rather than by ordering. And Canara
does not send over DLT at all: its header reads "Canara Bank", with no route,
no suffix and no six-character code to find, so a sender row may carry alias
text matched against the raw header. Text we recognise outranks a guess at the
header's shape, which matters more than it sounds: "Canara" is itself six
characters long, and read as a bare entity code it becomes `CANARA`, a code no
registry has ever contained.

A family the parsers do not cover is not lost. It lands in the review bucket
with the reason "no parser matched", which is how the next format announces
itself.

### Transfers and bill payments

Moving money from one of your own accounts to another is not an expense, and
neither is paying a credit-card bill — the card's spends were counted when they
happened, so counting the settlement too would double every rupee that passed
over that card. Both are stored and marked rather than dropped: a row that
quietly vanished would be re-stored by the next scan, and there would be no way
to see that the app had decided to ignore money. The list shows them struck
through, with the reason kept on the row.

Three strategies run, strongest first.

| Strategy | What matches | Why that order |
| --- | --- | --- |
| UPI reference | The same reference on a debit and a credit | Exact, and needs no time window at all, so a credit alert that lags by days still pairs |
| Counterparty name | A leg naming the account holder themselves | Survives a lagging alert too, and a bank truncating the name |
| Amount and window | Same amount, opposite direction, two different accounts, within an hour | Last resort: the only one that can pair two unrelated transactions, so it demands registered masks on both sides |

**None of them runs until you say which accounts are yours, and that is on
purpose.** Deciding that a transfer is internal means knowing your account
numbers, and this repository is public, so there are no defaults to seed: the
`my_accounts` table ships empty, you add your own from the debug screen on the
device, and the digits exist only in the on-device database. A fresh install
therefore detects no transfers at all and says so rather than guessing. Banks
disagree about how many digits they reveal — Canara shows three where Axis
shows four — so a registered mask is compared by digit suffix, never as
written.

One asymmetry is deliberate. A leg carrying no account mask at all can still
pair on its UPI reference, because absence of a mask is absence of evidence:
every message this app reads is an alert addressed to you, so a reference
appearing as both a debit and a credit cannot be a stranger's pair. A mask that
*is* present and is not registered is treated as not yours, which is the case
that distinction protects.

The reference strategy remains the design's main assumption, and it is still
unproven against a real matched pair.

### The month, categories and the total

The Expenses tab shows one month at a time, with the month's total above the
list and `‹ ›` to step back through earlier months. It will not step forward
past the current month, there being nothing there to show.

The total counts only rows of kind `EXPENSE`, which is how transfers and card
bill payments stay out of it. That rule lives in one place — `MonthlySummary`,
plain Java, summing the month's rows — rather than as a `WHERE` clause copied
across several queries where one copy could quietly come to disagree with the
others. The list and the total are computed from the same rows, so they cannot
contradict each other.

What was left out is shown under the total: "3 excluded from the total:
₹13,000.00 in transfers and card bills". A total that silently ignores money
looks exactly like a total that is wrong.

Categories are free text, assigned by tapping a row. Categories already used
are offered as chips, but typing is the interface: a category invented on the
spot needs no setting-up step, and no database migration — which is the whole
reason the column is not an enum. They are matched case-insensitively with
inner whitespace collapsed, so "Groceries", "groceries " and "Groceries" are
one category and not three, while the list still shows it spelt as it was
first typed. Keyword rules that assign categories automatically are backlog,
not this.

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
- **OE Demo** fills the app with invented data so it can be photographed and
  shown to someone without a real database being opened. Details below.

### Demo mode

The screenshots at the top of this file exist because of a problem worth
naming: the only way to show what the app does is to show the screen, and the
screen is full of where the owner shops, what they earn and what they owe.
A README is a public document. A real screenshot cannot go in one.

So demo mode writes thirteen invented expenses and four to-do items, and the
screenshots come from that. It is a debug-only screen; the entry point does
not exist in a release build at all.

Three properties make it safe to run on a phone that already holds real data:

- **Every demo row carries the entity code `DEMO`.** Nothing real does, because
  `DEMO` is not a DLT entity code any bank was ever issued.
- **Remove deletes by that marker**, not by truncating the table. There is
  deliberately no button anywhere in the app that clears all expenses, so a
  mis-tap on the demo screen cannot reach a real row. To-do items have no
  entity code, so those are deleted by their exact titles, all of which begin
  `Demo: `.
- **Insert is idempotent.** The rows carry fixed dedupe keys, so pressing it
  twice stores thirteen rows and not twenty-six.

The screen reports the counts after every action — total rows, of which demo,
of which real — so the state is visible rather than assumed.

The dates are generated relative to the current month rather than hardcoded,
spread proportionally across however much of the month has elapsed. A fixed
date would have made the screenshots stale within weeks, and clamping
everything to today produced the first attempt's tell-tale run of seven rows
all stamped with the same hour.

One thing demo mode does not touch is the calendar. The Today tab reads the
device calendar through the content provider and the app never writes to it,
which is a promise worth keeping even for a screenshot. The events in the
Today screenshot were inserted into the emulator's own calendar with `adb`,
from outside the app.

## Licence

MIT.
