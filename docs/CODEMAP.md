# Code map

What has been built, file by file; what each piece is responsible for; the
invariants the code quietly depends on; and what is still owed.

Verified against the tree on 13 December 2026.
**350 tests, 32 suites, 0 failed, 0 skipped.**

Companion documents: `README.md` explains the app to a reader. This file
explains the code to whoever changes it next. A private handover document kept
*outside* this repository holds the machine setup, git identities and the
pre-commit privacy scan values — it is not in version control, and deliberately
so.

---

## 1. Size

| | Files | Lines |
| --- | --- | --- |
| `app/src/main/java` | 65 | 5,520 |
| `app/src/debug/java` | 4 | 765 |
| `app/src/test/java` | 32 | 5,015 |

Test code is 89% of production code by line. That ratio is intentional: the
parsing layer is a pile of regexes against bank wording that nobody can verify
by reading, so it is verified by example instead.

Largest files, as a rough map of where the complexity sits:

```
447  test  SmsScannerTest
358  test  TransferClassifierTest
300  main  SmsScanner
293  main  ExpensesFragment
278  test  MonthlySummaryTest
274  debug PasteActivity
254  test  SmsScannerTransferTest
214  test  DateParserTest
213  test  DemoDataTest
204  debug DemoData
197  main  TransferClassifier
188  main  MonthlySummary
```

---

## 2. What each phase changed

Ten commits, eleven phases (Phase 1 was investigation, no code).

### Phase 2 — `95de015` · skeleton · 63 files, +1,738

Project created. Single `MainActivity` + Navigation component + three
placeholder fragments behind a `BottomNavigationView`. CI workflow with
Robolectric wired in from the very first commit, so the data layer could never
silently stop being tested. `SpikeActivity` (debug-only) added to answer one
question on real hardware: will this device grant `READ_SMS` to a sideloaded
app at all.

### Phase 3 — `c189124` · to-do on Room · +820 / −28

First real feature and the template every later tab copied:
`TodoItem` → `TodoDao` → `TodoRepository` → `TodoViewModel` → `TodoFragment`
+ `TodoAdapter`. `AppDatabase` created at version 1. Also fixed window insets
(content was drawing under the system bars) and a CI failure.

### Phase 4 — `fa84f5b` · Today tab · +808 / −11

`CalendarReader` reads `content://com.android.calendar` through the content
resolver. `DayRange` introduced the half-open `[start, end)` convention that
`MonthRange` later copied. The app only ever **reads** the calendar; there is
no write path and there should not be one.

### Phase 5 — `418fc6f` · money and dates · +635

`MoneyParser` and `DateParser`, as pure Java with no Android dependency, 350
lines of implementation against 350 lines of test. Money became **paise in a
`long`** here. `DateParser` handles the half-dozen date spellings Indian banks
use in message bodies.

### Phase 6 — `3aa868c` · senders and the filter · +1,222 / −4

`SenderNormaliser` decomposes Indian DLT headers (`JD-AXISBK-S`) and matches on
the **entity code only**. `KnownSender` + `SenderRegistry` seed the four banks.
`MessageFilter` returns one of three outcomes, not two — `DISCARD`, `REVIEW`,
`ACCEPT`. `PasteActivity` (debug-only) added so message wording could be tested
without waiting for a real SMS.

### Phase 7 — `fe36c28` · first parser end to end · +2,188 / −30

The spine. `Expense`, `ExpenseDao`, `ExpenseRepository`, `ReviewItem`,
`ScanState`, `SmsScanner`, `MessageKey`, `ParserRegistry`, `BankParser`, and
the first implementation (`AxisAccountParser`). The expenses tab became real.
Watermark scanning and dedupe landed here.

### Phase 8 — `33f1abe` · remaining parsers · +1,281 / −23

`AxisCardParser`, `CanaraParser`, `HdfcCardParser`, `HsbcCardParser`.
`SenderNormaliser` extended to handle Canara, which does not use DLT at all and
arrives as the free-text sender `Canara Bank`.

### Phase 9 — `9e98261` · transfers and bill payments · +2,324 / −13

The largest single change. New package `data/transfer/` with `TransferRules`,
`TransferClassifier`, `Classification`, `ExpenseLookup`, `DaoExpenseLookup`.
New entities `MyAccount` and `AppSetting`, plus `AccountRegistry` over them.
`Expense` gained `kind`, `transferReason`, `matchedExpenseId`. Database went to
version 6. Also contains the `AxisCardParser` fix described in section 7.

### Phase 10 — `e290716` · the month · +1,315 / −12

`MonthRange`, `MonthlySummary`, `CategoryTotal`. The expenses tab gained a
month header with previous/next navigation, a spent/received/excluded summary,
a category breakdown, and tap-to-categorise. `ExpensesViewModel` rewritten
around `Transformations.switchMap`.

### Phase 11 — `6fd540f` · demo data · +827

`DemoData` and `DemoActivity` (debug-only), two DAO seams
(`countByEntityCode`, `deleteByEntityCode`, `deleteByTitleIn`), and three
screenshots in `docs/screenshots/`.

---

## 3. Current inventory

### `data/` — entities, DAOs, repositories

| File | Responsibility |
| --- | --- |
| `AppDatabase` | Room database, **version 6**, 7 entities, file `organise-everything.db` |
| `Converters` | Room type converters for `Direction` and `TxnKind` |
| `TodoItem` / `TodoDao` / `TodoRepository` | To-do tab persistence |
| `KnownSender` / `KnownSenderDao` / `SenderRegistry` | Trusted sender entity codes; seeds `AXISBK`, `CANBNK`, `HDFCBK`, `HSBCIN` |
| `Expense` / `ExpenseDao` / `ExpenseRepository` | The central row and everything that reads or writes it |
| `ReviewItem` / `ReviewItemDao` | Messages from a trusted sender that no parser understood |
| `ScanState` / `ScanStateDao` | Single-row table holding the SMS watermark and `trackingSince` |
| `MyAccount` / `MyAccountDao` | The owner's own account and card digit masks. **Ships empty** |
| `AppSetting` / `AppSettingDao` | Key/value store; currently only `self_name` |
| `AccountRegistry` | Facade over `MyAccountDao` + `AppSettingDao`; produces a `TransferRules` snapshot |
| `TxnKind` | `EXPENSE` / `TRANSFER` / `BILL_PAYMENT` |
| `MonthRange` | Half-open `[start, end)` month window with a zone |
| `MonthlySummary` | Pure function: month's rows → totals and category breakdown |
| `CategoryTotal` | One row of that breakdown |

### `data/calendar/`

`CalendarReader` (content-resolver query), `DayRange` (half-open day window),
`Meeting` (immutable value).

### `data/parse/` — all pure Java, no Android

`BankParser` is the contract:

```java
public interface BankParser {
    @NonNull String family();
    @NonNull Optional<ParsedTransaction> parse(@Nullable String body);
}
```

Empty is normal and is not an error — it means "not my family". Five
implementations, registered in this order:

```java
.register("AXISBK", new AxisCardParser())
.register("AXISBK", new AxisAccountParser())
.register("CANBNK", new CanaraParser())
.register("HDFCBK", new HdfcCardParser())
.register("HSBCIN", new HsbcCardParser())
```

Two Axis parsers share one entity code, which is why each must refuse the
other's marker rather than relying on registration order. Plus `MoneyParser`,
`DateParser`, `ParsedTransaction`, `Direction`, `ParserRegistry`.

### `data/sms/`

| File | Responsibility |
| --- | --- |
| `SenderNormaliser` | DLT header → `NormalisedSender`; also handles free-text senders |
| `SenderLookup` | Is this entity code trusted? |
| `MessageFilter` | → `FilterDecision` carrying a `FilterOutcome` and a reason |
| `MessageKey` | Dedupe hash |
| `SmsScanner` | Orchestrates the whole pipeline; owns the watermark |
| `ScanResult` | `scanned`, `discarded`, `reviewed`, `stored`, `duplicates`, `excluded`, `from`, `to` |

### `data/transfer/`

| File | Responsibility |
| --- | --- |
| `TransferRules` | Immutable snapshot of "what is mine"; `MIN_MASK_DIGITS = 3`, `MIN_NAME_PREFIX = 6` |
| `TransferClassifier` | The decision; `WINDOW_MILLIS = 60 min` |
| `Classification` | `kind` + `reason` + optional `matchedExpenseId`; `countsAsSpending()` |
| `ExpenseLookup` | Interface, so classification tests need no database |
| `DaoExpenseLookup` | The one production implementation |

### `work/`

| File | Responsibility |
| --- | --- |
| `ScanWorker` | The six-hourly scan. Extends `Worker` so `doWork()` blocks until the scan finishes |
| `ScanScheduler` | Registers it under the unique name `periodic-sms-scan`, `INTERVAL_HOURS = 6` |

`OrganiseEverythingApp` (in the root package) calls `ScanScheduler` from
`onCreate()`, inside a catch — see section 6.2 for why that guard is not
optional.

### `ui/`

Three tabs, each Fragment + ViewModel + `ListAdapter`/`DiffUtil` adapter.
`ExpensesFragment` is the biggest at 293 lines because it owns the month
header, the category breakdown and the category dialog.

### `app/src/debug/` — absent from release builds

`SpikeActivity` (permission probe), `PasteActivity` (message/parser harness and
account registration), `DemoActivity` + `DemoData` (invented data for
screenshots).

---

## 4. Schema

`expenses`, unique index on `dedupeKey`:

| Column | Type | Notes |
| --- | --- | --- |
| `id` | `long` | autogenerated |
| `dedupeKey` | `String` | **unique index**; insert uses `OnConflictStrategy.IGNORE` |
| `amountPaise` | `long` | **paise, never a float** |
| `direction` | `Direction` | `DEBIT` / `CREDIT` |
| `accountMask` | `String?` | last digits only, never a full number |
| `counterparty` | `String?` | |
| `reference` | `String?` | UPI reference when present |
| `occurredAt` | `long` | epoch millis |
| `bodyTimestamp` | `Long?` | the time the message body claimed, when it gave one |
| `entityCode` | `String` | `AXISBK`, `CANBNK`, …, or `DEMO` |
| `family` | `String` | which parser produced it |
| `category` | `String?` | free text, nullable |
| `kind` | `TxnKind` | `EXPENSE` / `TRANSFER` / `BILL_PAYMENT` |
| `transferReason` | `String?` | human-readable *why* |
| `matchedExpenseId` | `Long?` | the other leg |

Other tables: `todo_items`, `known_senders`, `review_items`, `scan_state`
(single row), `my_accounts` (primary key is the digit mask), `app_settings`.

---

## 5. Invariants — break these and things fail quietly

1. **Money is paise in a `long`.** No float, no double, no `BigDecimal`
   round-trip through a string. Display formatting uses Indian lakh grouping.
2. **Ranges are half-open `[start, end)`.** `DayRange` and `MonthRange` both.
   A closed range double-counts the boundary row.
3. **Room `LiveData` does not execute until something observes it.**
   `getValue()` on an unobserved query is *always* `null`. This has caused two
   separate bugs (section 7). If you need a value outside an observer, hold it
   from one.
4. **Empty `Optional` from a parser is normal**, not an error. It means "not my
   family".
5. **A missing account mask is absence of evidence, not evidence of a
   stranger.** `TransferClassifier.isMineOrUnnamed()` encodes this. A mask that
   *is* present and is not registered is treated as not mine.
6. **`my_accounts` ships empty and has no seed path.** With nothing registered,
   `TransferRules.canMatch()` is false and everything is an expense. The app
   says so rather than guessing.
7. **The scanner never backfills.** It records a watermark on first run and
   reads nothing below it, ever. Combined with destructive migration (section
   6) this means lost rows are lost permanently.
8. **`DISCARD` stores nothing at all**, body included. An OTP that reached the
   database would be a privacy failure, not a cosmetic one.
9. **No `INTERNET` permission.** If a change appears to need one, the change is
   wrong.

---

## 6. Pending work, ranked by what it would cost to get wrong

### 6.1 Room migrations — done

Previously the highest-risk item in the codebase, and now closed.

`exportSchema = true`, the baseline is committed at
`app/schemas/com.shivankar.organiseeverything.data.AppDatabase/6.json`, and
`fallbackToDestructiveMigration()` is gone — replaced by
`AppDatabase.MIGRATIONS`, which is legitimately empty because no device holds
a schema older than 6.

`AppDatabaseMigrationTest` (5 tests) is the guard. Each one was verified by
mutation — deliberately reintroducing the fault and confirming the test fails:

| Mutation | Caught by |
| --- | --- |
| `fallbackToDestructiveMigration()` added back | `theDestructiveFallbackHasNotComeBack` |
| version bumped with no migration | 3 tests |
| `exportSchema` switched back to false | 4 tests |

`everyVersionGapIsBridgedByAMigration` is the one that arms itself: today the
oldest export equals the current version, so it passes trivially; the moment
`7.json` appears it starts demanding a `Migration(6, 7)`.

Two things to know. The schema version is read from the constant
`AppDatabase.VERSION`, not the annotation — `@Database` is compiled with
`RetentionPolicy.CLASS` and is simply absent at runtime, so reflecting on it
returns null. And the schemas are attached to the **debug** source set's
assets, because `MigrationTestHelper` reads them through the asset manager and
Robolectric resolves that to the merged assets of the variant under test, not
the test source set. Verified: the release APK contains no schema JSON, the
debug APK contains the 11 KB.

**The remaining obligation is procedural.** Bumping `AppDatabase.VERSION` now
requires a `Migration` in `MIGRATIONS`, a test here, and committing the new
JSON. The tests enforce the first two. Only git catches the third.

### 6.2 The periodic scan — done

`ScanWorker` runs every six hours, registered by `ScanScheduler` from
`OrganiseEverythingApp.onCreate()` under the unique name `periodic-sms-scan`.
WorkManager persists the registration and restores it after a reboot. The
foreground scan on `ExpensesFragment.onResume()` stays as it was; both now go
through `ExpenseRepository.scanBlocking()`, so there is one assembly of the
scanner rather than two to keep in step.

The worker extends `Worker`, not a listenable worker, deliberately: WorkManager
may stop the process the moment `doWork()` returns, and a scan still running
would be cut off between reading a message and storing it.

Three things this turned up that are worth carrying forward.

**Scheduling must not be able to stop the app from starting.** The first
version called `ScanScheduler` straight from `onCreate()` with no guard, and
took down all 29 existing Robolectric suites, because WorkManager is not
initialised there and an exception out of `onCreate()` means the app does not
launch at all. It is caught and logged now. `ScanScheduler` itself stays
strict so its own tests still see real failures;
`OrganiseEverythingAppTest` covers the recovery path.

**The interval and the lookback do not have to agree.**
`SmsScanner.LOOKBACK_MILLIS` is measured back from `lastScannedAt`, not from
now, so a run that Doze delays by ten hours still re-reads from six hours
before the last *successful* scan and covers the gap. The interval decides how
promptly a message is noticed, not whether it is noticed.

**WorkManager merged four permissions into the manifest** —
`ACCESS_NETWORK_STATE`, `WAKE_LOCK`, `RECEIVE_BOOT_COMPLETED`,
`FOREGROUND_SERVICE`. `INTERNET` is still absent, verified against the built
release APK. The README lists them. Trimming the two that are unused needs
device verification first, because WorkManager builds its network tracker
eagerly regardless of whether any job constrains on connectivity.

One honest gap in the tests: `KEEP` versus `UPDATE` is not distinguishable.
Measured on WorkManager 2.12, re-enqueueing an identical request under either
policy leaves the work id and the next scheduled time untouched, so a mutation
between them passes. What the test does catch is work piling up or the
registration being replaced.

### 6.3 `AXIS_CARD` spend wording is provisional

No real Axis card *purchase* alert has ever been seen. The pattern is an
educated expectation. The first real one will land in the review bucket, which
is the designed path for correcting it — but until then, treat that parser's
spend branch as unverified.

### 6.4 Exits that only hardware can close

- **Phase 1.** Whether a sideloaded non-default-SMS app can hold `READ_SMS`
  past Samsung One UI's Restricted Settings. Needs the physical S26 Ultra.
- **Phase 9.** Needs one real transfer between two of the owner's own accounts
  to confirm both legs carry the same UPI reference.
- Still-wanted fixtures: a matched self-transfer pair, a real AutoPay *debit*
  alert, an Axis account credit (salary).

### 6.5 Smaller, real

- **The Phase 10 category-chip fix is verified on the emulator only**, not by a
  unit test. It is the one behaviour in the app proven by eye alone.
- **`ExpensesFragment` is 293 lines** and now owns the list, the month header,
  the summary, the category breakdown and a dialog. It is the next thing that
  will become unpleasant to change.
- **`ExpenseDao.deleteAll()` and `TodoDao.deleteAll()` exist** and are called by
  **no production or debug code** — tests only, verified by grep. Keep it that
  way: demo removal deletes by entity code and by exact title precisely so that
  no code path can clear the table.
- **Phase 11 is still unmarked in the plan document** (artifact rev 28).

---

## 7. Bugs worth remembering, because they will recur in kind

- **The one-way parser exclusion (fixed in Phase 9).** `AxisAccountParser`
  refused bodies containing `card no.`, but `AxisCardParser` never refused
  `A/c no.` — and it is registered first. A bill payment was therefore booked
  as a card *spend* under the wrong mask, destroying the field that
  bill-payment detection reads. Fixed with an `ACCOUNT_MARKER` refusal and
  regression tests on both sides. The README's "mutually exclusive by
  construction" was false until then.
  **Lesson: with two parsers on one entity code, exclusion must be symmetric.**
- **Unobserved `LiveData` returns null — twice.** The Phase 7 review count and
  the Phase 10 category chips. Same root cause, three phases apart.
- **The retro-marked leg was never counted.** When a transfer pair matched, the
  earlier row was updated but `ScanResult.excluded` was not incremented, so the
  status line under-reported by one on every pair. Found by a test, not by eye.
  Fixed with `markKindIfSpending(...)`, guarded by `AND kind = 'EXPENSE'` and
  returning an `int` so the caller can count it.
- **Demo dates piled onto today.** Clamping the day-of-month was not enough — a
  row written for 19:05 on a day clamped to today still lands in the future.
  Fixed by clamping the instant itself and spreading proportionally.

---

## 8. Recipes

### Add a parser for a new bank

1. Implement `BankParser`; return `Optional.empty()` for anything not yours.
2. If the bank shares an entity code with an existing parser, **both** must
   refuse the other's marker. See section 7.
3. Register it in `ParserRegistry` under the entity code.
4. Seed the sender in `SenderRegistry` if the bank is new.
5. Write a test class with fixtures that keep the structure of the real message
   and **regenerate every value** — no real amounts, digits or names.

### Add a column to `expenses`

1. Add the field to `Expense`; add a `Converter` if it is an enum.
2. Bump `AppDatabase.VERSION` (the constant; the annotation reads it).
3. **Write the `Migration`**, add it to `AppDatabase.MIGRATIONS`, and test it
   in `AppDatabaseMigrationTest`. There is no destructive fallback any more, so
   skipping this throws at launch rather than emptying the table. Commit the
   newly exported `app/schemas/<version>.json`.
4. Extend `MonthlySummary` if it affects the total.

### Add a debug screen

Put it in `app/src/debug/`, declare it in the debug manifest with a
`LAUNCHER` intent filter, and add its strings to the debug `strings.xml`. It
will not exist in a release build.

---

## 9. Test map

By test package, counted from the JUnit XML rather than estimated:

| Package | Suites | Tests |
| --- | ---: | ---: |
| `data.parse` | 8 | 105 |
| `data` | 9 | 82 |
| `data.sms` | 5 | 80 |
| `data.transfer` | 2 | 37 |
| `debug` | 2 | 21 |
| `data.calendar` | 2 | 17 |
| `work` | 2 | 6 |
| *(root — `MainActivityTest`, `OrganiseEverythingAppTest`)* | 2 | 2 |
| **Total** | **32** | **350** |

Note that transfer coverage is wider than the `data.transfer` row suggests:
`ExpenseDaoTransferTest` (8) sits in `data` and `SmsScannerTransferTest` (9) in
`data.sms`, so the feature is really covered by 54 tests across four suites.

Robolectric (`@Config(sdk = 34)`) backs anything touching Room or Android;
everything else is plain JUnit.

**"BUILD SUCCESSFUL" is not evidence.** Every phase ends by clearing
`app/build/test-results` and parsing the XML for per-test counts, confirming
zero failures *and* zero skipped — a green build with silently skipped tests
looks identical to a real pass.

```
rm -rf app/build/test-results && ./gradlew testDebugUnitTest
```

Note `./gradlew test` is a lifecycle task and rejects `--tests`; use
`testDebugUnitTest --tests '*MoneyParserTest'` to run one class.

---

## 10. Feature backlog

Not started. None is filed as an issue, because the `gh` CLI on the
development machine has no login for this repository's account.

1. **Rule-based merchant categorisation** — user-editable keyword list mapping
   merchant substrings to categories, applied at store time and re-appliable to
   existing rows. The `category` column already exists.
2. **Budget limits with alerts** — per-category monthly cap, local notification
   on breach. `MonthlySummary` already computes the totals.
3. **Morning summary notification** — yesterday's spend and today's meetings.
   Local notification only; no push, ever.
4. **Recurring-payment detection** — flag merchants recurring at roughly the
   same amount and interval across months.
5. **CSV export** — to a user-picked file via SAF. Export is a form of sharing,
   so it must be explicit and never automatic.
6. **Further parsers as formats appear in review** — the review bucket is the
   queue.
7. **Debug-only "rescan the last N days"** — temporarily lower the watermark so
   parser work can be tested against real history without weakening the
   production path.
