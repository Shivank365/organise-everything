package com.shivankar.organiseeverything.data;

import android.content.ContentResolver;
import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.shivankar.organiseeverything.data.parse.ParserRegistry;
import com.shivankar.organiseeverything.data.sms.MessageFilter;
import com.shivankar.organiseeverything.data.sms.ScanResult;
import com.shivankar.organiseeverything.data.sms.SmsScanner;
import com.shivankar.organiseeverything.data.transfer.DaoExpenseLookup;
import com.shivankar.organiseeverything.data.transfer.TransferClassifier;
import com.shivankar.organiseeverything.data.transfer.TransferRules;

import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Runs scans off the main thread and hands the UI a live list.
 *
 * <p>Single-threaded on purpose: two scans can never interleave, so the
 * watermark cannot be advanced by one while the other is still reading.
 */
public class ExpenseRepository {

    private final ExpenseDao expenses;
    private final ReviewItemDao reviews;
    private final ScanStateDao scanState;
    private final SenderRegistry senders;
    private final AccountRegistry myAccounts;
    private final ContentResolver resolver;
    private final ZoneId zone;
    private final Executor io;

    @Nullable
    private final ExecutorService owned;

    private final MutableLiveData<String> lastScan = new MutableLiveData<>();

    public ExpenseRepository(@NonNull Context context) {
        AppDatabase db = AppDatabase.get(context);
        ExecutorService service = Executors.newSingleThreadExecutor();

        this.expenses = db.expenseDao();
        this.reviews = db.reviewItemDao();
        this.scanState = db.scanStateDao();
        this.senders = new SenderRegistry(db.knownSenderDao());
        this.myAccounts = new AccountRegistry(db.myAccountDao(), db.appSettingDao());
        this.resolver = context.getContentResolver();
        this.zone = ZoneId.systemDefault();
        this.io = service;
        this.owned = service;
    }

    /** Test seam. */
    public ExpenseRepository(@NonNull ExpenseDao expenses,
                             @NonNull ReviewItemDao reviews,
                             @NonNull ScanStateDao scanState,
                             @NonNull SenderRegistry senders,
                             @NonNull AccountRegistry myAccounts,
                             @NonNull ContentResolver resolver,
                             @NonNull ZoneId zone,
                             @NonNull Executor io) {
        this.expenses = expenses;
        this.reviews = reviews;
        this.scanState = scanState;
        this.senders = senders;
        this.myAccounts = myAccounts;
        this.resolver = resolver;
        this.zone = zone;
        this.io = io;
        this.owned = null;
    }

    public LiveData<List<Expense>> observeAll() {
        return expenses.observeAll();
    }

    /** One month's rows. A new LiveData per month, which is what switchMap wants. */
    @NonNull
    public LiveData<List<Expense>> observeMonth(@NonNull MonthRange range) {
        return expenses.observeBetween(range.startMillis, range.endMillis);
    }

    @NonNull
    public LiveData<List<String>> observeCategories() {
        return expenses.observeCategories();
    }

    /** Blank clears it: an empty category is no category, not a category named "". */
    public void setCategory(long expenseId, @Nullable String category) {
        String trimmed = category == null ? "" : category.trim().replaceAll("\\s+", " ");
        io.execute(() -> expenses.setCategory(expenseId, trimmed.isEmpty() ? null : trimmed));
    }

    @NonNull
    public ZoneId zone() {
        return zone;
    }

    public LiveData<Integer> observeReviewCount() {
        return reviews.observeUnresolvedCount();
    }

    /** What the last scan did, for the status line. */
    public LiveData<String> observeLastScan() {
        return lastScan;
    }

    /**
     * Reads everything newer than the watermark. Safe to call on every resume:
     * the first call only sets the watermark, and a repeat covering the same
     * window stores nothing.
     */
    public void scan() {
        io.execute(() -> lastScan.postValue(scanBlocking().toString()));
    }

    /**
     * The scan itself, on the calling thread.
     *
     * <p>Exists for {@code ScanWorker}, which is already on a background
     * thread and must not return from {@code doWork()} until the work is
     * finished — handing it back early lets WorkManager kill the process
     * mid-scan. Both callers come through here rather than each assembling
     * their own scanner, because two assemblies are two things to keep in step
     * and they would not stay in step.
     *
     * <p>Concurrent scans are safe by design rather than by locking:
     * {@code scanUpTo} returns early when the watermark has already passed
     * {@code now}, and the inserts are idempotent on {@code dedupeKey}. The
     * worst a race costs is a duplicate count in the status line.
     */
    @NonNull
    public ScanResult scanBlocking() {
        long now = System.currentTimeMillis();
        senders.ensureSeeded(now);

        // Built fresh each scan, so a sender or an account added since the
        // last one is picked up without restarting the app.
        TransferRules rules = myAccounts.snapshot();
        SmsScanner scanner = new SmsScanner(
                new MessageFilter(senders.snapshot()),
                ParserRegistry.withDefaults(),
                expenses,
                reviews,
                scanState,
                zone,
                new TransferClassifier(rules, new DaoExpenseLookup(expenses)));

        return scanner.scanUpTo(resolver, now);
    }

    /** The user's own accounts, for the debug screen to edit. */
    @NonNull
    public AccountRegistry accounts() {
        return myAccounts;
    }

    public void shutdown() {
        if (owned != null) {
            owned.shutdown();
        }
    }
}
