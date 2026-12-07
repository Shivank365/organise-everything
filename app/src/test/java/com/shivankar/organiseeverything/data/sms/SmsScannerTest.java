package com.shivankar.organiseeverything.data.sms;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.database.MatrixCursor;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;

import com.shivankar.organiseeverything.data.AppDatabase;
import com.shivankar.organiseeverything.data.Expense;
import com.shivankar.organiseeverything.data.ExpenseDao;
import com.shivankar.organiseeverything.data.ReviewItem;
import com.shivankar.organiseeverything.data.ReviewItemDao;
import com.shivankar.organiseeverything.data.ScanState;
import com.shivankar.organiseeverything.data.ScanStateDao;
import com.shivankar.organiseeverything.data.parse.AxisAccountParser;
import com.shivankar.organiseeverything.data.parse.Direction;
import com.shivankar.organiseeverything.data.parse.ParserRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

/**
 * The whole slice, end to end, with a MatrixCursor standing in for the inbox.
 *
 * <p>Fixtures keep the shape of real bank alerts and invent every value: the
 * amounts, masked accounts, UPI references and counterparties are all made up.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class SmsScannerTest {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    private static final String AXIS = "JD-AXISBK-S";
    private static final String HDFC = "JD-HDFCBK-S";

    private static final String DEBIT_BODY =
            "INR 450.00 debited from A/c no. XX4903 on 06-12-26, 21:03:32 "
                    + "UPI/P2A/123456789012/EXAMPLE PAYEE. Avl Bal INR 12,500.00";

    private static final String CREDIT_BODY =
            "A/c no. XX9087 credited with INR 450.00 on 06-12-26, 21:03:32 "
                    + "UPI/P2A/123456789012/EXAMPLE PAYEE. Avl Bal INR 62,500.00";

    private AppDatabase db;
    private ExpenseDao expenses;
    private ReviewItemDao reviews;
    private ScanStateDao scanState;
    private SmsScanner scanner;

    @Before
    public void openDatabase() {
        db = Room.inMemoryDatabaseBuilder(
                        ApplicationProvider.getApplicationContext(), AppDatabase.class)
                .allowMainThreadQueries()
                .build();
        expenses = db.expenseDao();
        reviews = db.reviewItemDao();
        scanState = db.scanStateDao();
        scanner = new SmsScanner(
                new MessageFilter(SenderLookup.of("AXISBK", "HDFCBK")),
                ParserRegistry.withDefaults(),
                expenses,
                reviews,
                scanState,
                IST);
    }

    @After
    public void closeDatabase() {
        db.close();
    }

    /** One inbox row, in the scanner's own projection order. */
    private static MatrixCursor inbox(Object[]... rows) {
        MatrixCursor cursor = new MatrixCursor(SmsScanner.PROJECTION);
        for (Object[] row : rows) {
            cursor.addRow(row);
        }
        return cursor;
    }

    private static Object[] row(long id, String sender, long receivedAt, String body) {
        return new Object[]{id, sender, receivedAt, body};
    }

    private android.content.ContentResolver resolver() {
        return ApplicationProvider.getApplicationContext().getContentResolver();
    }

    private static ScanState stateAt(long trackingSince, long lastScannedAt) {
        ScanState state = new ScanState();
        state.trackingSince = trackingSince;
        state.lastScannedAt = lastScannedAt;
        return state;
    }

    @Test
    public void storesAnAxisDebit() {
        ScanResult result = scanner.process(
                inbox(row(1, AXIS, 1_765_000_000_000L, DEBIT_BODY)));

        assertEquals(1, result.scanned);
        assertEquals(1, result.stored);
        assertEquals(0, result.reviewed);
        assertEquals(0, result.duplicates);

        List<Expense> all = expenses.getAllOnce();
        assertEquals(1, all.size());
        Expense e = all.get(0);
        assertEquals(45000L, e.amountPaise);
        assertEquals(Direction.DEBIT, e.direction);
        assertEquals("XX4903", e.accountMask);
        assertEquals("EXAMPLE PAYEE", e.counterparty);
        assertEquals("123456789012", e.reference);
        assertEquals("AXISBK", e.entityCode);
        assertEquals(AxisAccountParser.FAMILY, e.family);
    }

    @Test
    public void theExpenseDateIsTheSmsTimestampNotTheOneInTheBody() {
        // The body says 06-12-26 21:03:32. The inbox says otherwise, and the
        // inbox wins: the in-body timestamp is kept for reference only.
        long receivedAt = 1_700_000_000_000L;
        scanner.process(inbox(row(1, AXIS, receivedAt, DEBIT_BODY)));

        Expense e = expenses.getAllOnce().get(0);
        assertEquals(receivedAt, e.occurredAt);
        assertNotNull(e.bodyTimestamp);
        assertEquals(
                LocalDateTime.of(2026, 12, 6, 21, 3, 32).atZone(IST).toInstant().toEpochMilli(),
                (long) e.bodyTimestamp);
    }

    @Test
    public void aSecondScanOfTheSameMessageStoresNothingNew() {
        // The exit criterion of this phase, in test form.
        scanner.process(inbox(row(1, AXIS, 1_765_000_000_000L, DEBIT_BODY)));
        ScanResult second = scanner.process(
                inbox(row(1, AXIS, 1_765_000_000_000L, DEBIT_BODY)));

        assertEquals(0, second.stored);
        assertEquals(1, second.duplicates);
        assertEquals(1, expenses.count());
    }

    @Test
    public void aRescanWithADriftedTimestampStillDeduplicates() {
        // The reference keys this message, so the timestamp is irrelevant.
        scanner.process(inbox(row(1, AXIS, 1_765_000_000_000L, DEBIT_BODY)));
        scanner.process(inbox(row(1, AXIS, 1_765_000_999_000L, DEBIT_BODY)));

        assertEquals(1, expenses.count());
    }

    @Test
    public void bothLegsOfATransferAreStoredSeparately() {
        ScanResult result = scanner.process(inbox(
                row(1, AXIS, 1_765_000_000_000L, DEBIT_BODY),
                row(2, AXIS, 1_765_000_001_000L, CREDIT_BODY)));

        assertEquals(2, result.stored);
        assertEquals(0, result.duplicates);
        assertEquals(2, expenses.count());
    }

    @Test
    public void anOtpLeavesNoTraceAtAll() {
        // Not an expense, not a review row. The body is never written down.
        ScanResult result = scanner.process(inbox(
                row(1, AXIS, 1_765_000_000_000L,
                        "123456 is your OTP for a transaction of INR 450.00. "
                                + "Do not share it with anyone")));

        assertEquals(1, result.discarded);
        assertEquals(0, expenses.count());
        assertEquals(0, reviews.getAllOnce().size());
    }

    @Test
    public void aPromotionalSenderLeavesNoTrace() {
        ScanResult result = scanner.process(inbox(
                row(1, "JD-AXISBK-P", 1_765_000_000_000L,
                        "Get a personal loan of INR 5,00,000 credited instantly")));

        assertEquals(1, result.discarded);
        assertEquals(0, expenses.count());
        assertEquals(0, reviews.getAllOnce().size());
    }

    @Test
    public void aMandateAlertIsParkedForReview() {
        ScanResult result = scanner.process(inbox(
                row(1, AXIS, 1_765_000_000_000L,
                        "e-mandate of INR 500.00 registered on A/c no. XX4903 "
                                + "for EXAMPLE BILLER")));

        assertEquals(1, result.reviewed);
        assertEquals(0, expenses.count());
        List<ReviewItem> parked = reviews.getAllOnce();
        assertEquals(1, parked.size());
        assertEquals("mandate activation or change, no money moved", parked.get(0).reason);
    }

    @Test
    public void aKnownSenderNoParserHandlesIsParkedAndNotLost() {
        // HDFC is a known sender with no parser yet. It must land in review,
        // not vanish.
        ScanResult result = scanner.process(inbox(
                row(1, HDFC, 1_765_000_000_000L,
                        "Rs 820.50 debited from a/c 4417 on 06-12-26 to EXAMPLE SHOP")));

        assertEquals(1, result.reviewed);
        assertEquals(0, expenses.count());
        List<ReviewItem> parked = reviews.getAllOnce();
        assertEquals("no parser matched", parked.get(0).reason);
        assertEquals("HDFCBK", parked.get(0).entityCode);
        assertEquals(HDFC, parked.get(0).rawSender);
    }

    @Test
    public void anUnknownSenderTalkingAboutMoneyIsParked() {
        ScanResult result = scanner.process(inbox(
                row(1, "VM-NEWBNK-S", 1_765_000_000_000L,
                        "INR 300.00 debited from your wallet on 06-12-26")));

        assertEquals(1, result.reviewed);
        assertEquals("unknown sender", reviews.getAllOnce().get(0).reason);
    }

    @Test
    public void aReviewRowIsNotParkedTwice() {
        String body = "e-mandate of INR 500.00 registered on A/c no. XX4903";
        scanner.process(inbox(row(1, AXIS, 1_765_000_000_000L, body)));
        ScanResult second = scanner.process(inbox(row(1, AXIS, 1_765_000_000_000L, body)));

        assertEquals(0, second.reviewed);
        assertEquals(1, second.duplicates);
        assertEquals(1, reviews.getAllOnce().size());
    }

    @Test
    public void aMixedBatchIsSortedIntoThreeBuckets() {
        ScanResult result = scanner.process(inbox(
                row(1, AXIS, 1_765_000_000_000L, DEBIT_BODY),
                row(2, AXIS, 1_765_000_001_000L, "987654 is your OTP, do not share"),
                row(3, HDFC, 1_765_000_002_000L, "Rs 10.00 debited from a/c 4417"),
                row(4, "JD-AXISBK-P", 1_765_000_003_000L, "Pre-approved offer, apply now")));

        assertEquals(4, result.scanned);
        assertEquals(1, result.stored);
        assertEquals(1, result.reviewed);
        assertEquals(2, result.discarded);
    }

    @Test
    public void anEmptyCursorIsNotAnError() {
        ScanResult result = scanner.process(inbox());

        assertEquals(0, result.scanned);
    }

    @Test
    public void aNullCursorIsNotAnError() {
        // A content provider is allowed to hand back null, and a permission
        // revoked mid-scan is exactly when it will.
        ScanResult result = scanner.process(null);

        assertEquals(0, result.scanned);
    }

    @Test
    public void theFirstRunSetsTheWatermarkAndReadsNoHistory() {
        // No backfill, ever. Tracking starts the moment the app is installed.
        assertNull(scanState.get());

        long now = 1_765_000_000_000L;
        ScanResult result = scanner.scanUpTo(resolver(), now);

        assertTrue(result.initialisedWatermark);
        assertEquals(0, result.scanned);
        ScanState state = scanState.get();
        assertNotNull(state);
        assertEquals(now, state.lastScannedAt);
        assertEquals(ScanState.SINGLETON_ID, state.id);
    }

    @Test
    public void aLaterScanAdvancesTheWatermark() {
        long first = 1_765_000_000_000L;
        scanner.scanUpTo(resolver(), first);

        long second = first + 60_000L;
        ScanResult result = scanner.scanUpTo(resolver(), second);

        assertTrue("the second run must read, not initialise", !result.initialisedWatermark);
        assertEquals(first, result.from);
        assertEquals(second, result.to);
        assertEquals(second, scanState.get().lastScannedAt);
    }

    @Test
    public void theWindowLooksBackButNeverBeforeTrackingStarted() {
        // The guarantee: a lookback must not become a backfill.
        long installed = 1_765_000_000_000L;
        scanner.scanUpTo(resolver(), installed);

        ScanResult justAfter = scanner.scanUpTo(resolver(), installed + 60_000L);
        assertEquals(installed, justAfter.from);
    }

    @Test
    public void onceTrackingIsOldEnoughTheWindowOverlapsTheLastScan() {
        // A message can be inserted with a date older than a watermark the
        // scanner has already passed. The overlap is what stops it being lost.
        long installed = 1_765_000_000_000L;
        scanState.upsert(stateAt(installed, installed + SmsScanner.LOOKBACK_MILLIS * 2));

        long now = installed + SmsScanner.LOOKBACK_MILLIS * 2 + 1_000L;
        ScanResult result = scanner.scanUpTo(resolver(), now);

        assertEquals(installed + SmsScanner.LOOKBACK_MILLIS, result.from);
        assertEquals(now, result.to);
    }

    @Test
    public void theFirstRunRecordsWhenTrackingStarted() {
        long now = 1_765_000_000_000L;
        scanner.scanUpTo(resolver(), now);

        assertEquals(now, scanState.get().trackingSince);
    }

    @Test
    public void aClockThatWentBackwardsDoesNotMoveTheWatermark() {
        long first = 1_765_000_000_000L;
        scanner.scanUpTo(resolver(), first);

        scanner.scanUpTo(resolver(), first - 5_000L);

        assertEquals(first, scanState.get().lastScannedAt);
    }
}
