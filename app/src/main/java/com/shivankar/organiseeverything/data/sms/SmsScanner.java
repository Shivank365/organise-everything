package com.shivankar.organiseeverything.data.sms;

import android.content.ContentResolver;
import android.database.Cursor;
import android.provider.Telephony;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;

import com.shivankar.organiseeverything.data.Expense;
import com.shivankar.organiseeverything.data.ExpenseDao;
import com.shivankar.organiseeverything.data.ReviewItem;
import com.shivankar.organiseeverything.data.ReviewItemDao;
import com.shivankar.organiseeverything.data.ScanState;
import com.shivankar.organiseeverything.data.ScanStateDao;
import com.shivankar.organiseeverything.data.parse.ParsedTransaction;
import com.shivankar.organiseeverything.data.parse.ParserRegistry;

import java.time.ZoneId;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

/**
 * Reads the inbox forward from a watermark.
 *
 * <p>There is no broadcast receiver. The inbox is the source of truth, so one
 * code path handles a message that arrives while the app is open and one that
 * arrived while Samsung had the app asleep for two days. Correctness stops
 * depending on when a background job fires.
 *
 * <p>The first run sets the watermark to now and reads nothing: tracking
 * starts at install, and no history is ever touched.
 */
public class SmsScanner {

    private static final String TAG = "SmsScanner";

    @VisibleForTesting
    public static final String[] PROJECTION = {
            Telephony.Sms.Inbox._ID,
            Telephony.Sms.Inbox.ADDRESS,
            Telephony.Sms.Inbox.DATE,
            Telephony.Sms.Inbox.BODY,
    };

    @VisibleForTesting public static final int COL_ID = 0;
    @VisibleForTesting public static final int COL_ADDRESS = 1;
    @VisibleForTesting public static final int COL_DATE = 2;
    @VisibleForTesting public static final int COL_BODY = 3;

    /**
     * How far back each scan re-reads.
     *
     * <p>Not caution: a measured failure. The {@code date} column is the time
     * the network says the message was sent, which is not the order rows are
     * inserted in. A message was observed appearing in the provider with a
     * date <em>older</em> than a watermark the scanner had already passed, and
     * it was then skipped for good. Re-reading a window costs nothing because
     * the inserts are idempotent; losing a transaction costs a wrong total.
     */
    @VisibleForTesting
    public static final long LOOKBACK_MILLIS = TimeUnit.HOURS.toMillis(6);

    private static final String WINDOW =
            Telephony.Sms.Inbox.DATE + " > ? AND " + Telephony.Sms.Inbox.DATE + " <= ?";

    private final MessageFilter filter;
    private final ParserRegistry parsers;
    private final ExpenseDao expenses;
    private final ReviewItemDao reviews;
    private final ScanStateDao scanState;
    private final ZoneId zone;

    public SmsScanner(@NonNull MessageFilter filter,
                      @NonNull ParserRegistry parsers,
                      @NonNull ExpenseDao expenses,
                      @NonNull ReviewItemDao reviews,
                      @NonNull ScanStateDao scanState,
                      @NonNull ZoneId zone) {
        this.filter = filter;
        this.parsers = parsers;
        this.expenses = expenses;
        this.reviews = reviews;
        this.scanState = scanState;
        this.zone = zone;
    }

    /** Scans everything newer than the watermark and up to {@code now}. */
    @NonNull
    public ScanResult scanUpTo(@NonNull ContentResolver resolver, long now) {
        ScanState state = scanState.get();
        if (state == null) {
            ScanState fresh = new ScanState();
            fresh.lastScannedAt = now;
            fresh.trackingSince = now;
            scanState.upsert(fresh);

            ScanResult result = new ScanResult();
            result.initialisedWatermark = true;
            result.from = now;
            result.to = now;
            return result;
        }

        if (now <= state.lastScannedAt) {
            // The clock moved backwards, or two scans raced. Nothing to do.
            ScanResult nothing = new ScanResult();
            nothing.from = state.lastScannedAt;
            nothing.to = now;
            return nothing;
        }

        // Clamped to trackingSince: the lookback must never become a backfill.
        long from = Math.max(state.trackingSince, state.lastScannedAt - LOOKBACK_MILLIS);

        ScanResult result;
        try (Cursor cursor = resolver.query(
                Telephony.Sms.Inbox.CONTENT_URI,
                PROJECTION,
                WINDOW,
                new String[]{Long.toString(from), Long.toString(now)},
                Telephony.Sms.Inbox.DATE + " ASC")) {
            result = process(cursor);
        } catch (SecurityException e) {
            Log.w(TAG, "READ_SMS not held; nothing scanned");
            ScanResult denied = new ScanResult();
            denied.from = from;
            denied.to = now;
            return denied;
        }

        // Advanced only after the rows were processed. The inserts are
        // idempotent, so re-reading a window costs nothing but a duplicate count.
        state.lastScannedAt = now;
        scanState.upsert(state);

        result.from = from;
        result.to = now;
        return result;
    }

    /**
     * Runs the pipeline over an already-opened cursor. Split out so the whole
     * slice can be tested against a MatrixCursor with no inbox and no device.
     */
    @NonNull
    @VisibleForTesting
    public ScanResult process(@Nullable Cursor cursor) {
        ScanResult result = new ScanResult();
        if (cursor == null) {
            return result;
        }
        while (cursor.moveToNext()) {
            String address = cursor.getString(COL_ADDRESS);
            String body = cursor.getString(COL_BODY);
            long receivedAt = cursor.getLong(COL_DATE);
            result.scanned++;

            FilterDecision decision = filter.decide(address, body);
            switch (decision.outcome) {
                case DISCARD:
                    // Nothing is written. Not a row, not a counter on disk.
                    result.discarded++;
                    break;

                case REVIEW:
                    park(result, decision, address, body, receivedAt, decision.reason);
                    break;

                case ACCEPT:
                default:
                    Optional<ParsedTransaction> parsed =
                            parsers.parse(decision.sender.entityCode, body);
                    if (parsed.isPresent()) {
                        store(result, decision, parsed.get(), body, receivedAt);
                    } else {
                        // A known sender nobody could parse is exactly what the
                        // review bucket is for: it must not be silently lost.
                        park(result, decision, address, body, receivedAt, "no parser matched");
                    }
                    break;
            }
        }
        return result;
    }

    private void store(@NonNull ScanResult result,
                       @NonNull FilterDecision decision,
                       @NonNull ParsedTransaction parsed,
                       @Nullable String body,
                       long receivedAt) {
        Expense expense = new Expense();
        expense.dedupeKey = MessageKey.forTransaction(
                decision.sender.entityCode, parsed.direction, parsed.reference, body, receivedAt);
        expense.amountPaise = parsed.amountPaise;
        expense.direction = parsed.direction;
        expense.accountMask = parsed.accountMask;
        expense.counterparty = parsed.counterparty;
        expense.reference = parsed.reference;
        expense.occurredAt = receivedAt;
        expense.bodyTimestamp = parsed.bodyTimestamp == null
                ? null
                : parsed.bodyTimestamp.atZone(zone).toInstant().toEpochMilli();
        expense.entityCode = decision.sender.entityCode == null ? "" : decision.sender.entityCode;
        expense.family = parsed.family;

        if (expenses.insertIgnoringDuplicate(expense) == -1L) {
            result.duplicates++;
        } else {
            result.stored++;
        }
    }

    private void park(@NonNull ScanResult result,
                      @NonNull FilterDecision decision,
                      @Nullable String address,
                      @Nullable String body,
                      long receivedAt,
                      @NonNull String reason) {
        ReviewItem item = new ReviewItem();
        item.dedupeKey = MessageKey.forReview(decision.sender.entityCode, body, receivedAt);
        item.rawSender = address == null ? "" : address;
        item.entityCode = decision.sender.entityCode;
        item.body = body == null ? "" : body;
        item.receivedAt = receivedAt;
        item.reason = reason;

        if (reviews.insertIgnoringDuplicate(item) == -1L) {
            result.duplicates++;
        } else {
            result.reviewed++;
        }
    }
}
