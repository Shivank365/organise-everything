package com.shivankar.organiseeverything.data.sms;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.database.MatrixCursor;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;

import com.shivankar.organiseeverything.data.AccountRegistry;
import com.shivankar.organiseeverything.data.AppDatabase;
import com.shivankar.organiseeverything.data.Expense;
import com.shivankar.organiseeverything.data.ExpenseDao;
import com.shivankar.organiseeverything.data.TxnKind;
import com.shivankar.organiseeverything.data.parse.Direction;
import com.shivankar.organiseeverything.data.parse.ParserRegistry;
import com.shivankar.organiseeverything.data.transfer.DaoExpenseLookup;
import com.shivankar.organiseeverything.data.transfer.TransferClassifier;
import com.shivankar.organiseeverything.data.transfer.TransferRules;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.time.ZoneId;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The exit criterion for this phase, in miniature: a transfer out of one
 * account and into another produces no spending.
 *
 * <p>The real criterion needs a real matched pair from the phone. This proves
 * the machinery on fixtures that keep the shape of the two banks' alerts and
 * invent every value — including the account digits, which are registered here
 * in the test exactly as the user registers their own on the device.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class SmsScannerTransferTest {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    private static final String AXIS = "JD-AXISBK-S";
    private static final String CANARA = "CanaraBank";

    private static final long NOON = 1_800_000_000_000L;
    private static final long MINUTE = 60_000L;

    /** Axis debit leg, carrying the UPI reference. */
    private static final String AXIS_DEBIT =
            "INR 5,000.00 debited from A/c no. XX4903 on 05-11-26, 10:02:11 "
                    + "UPI/P2A/123456789012/EXAMPLE PAYEE. Avl Bal INR 12,500.00";

    /** Canara credit leg, the same reference, a three-digit mask. */
    private static final String CANARA_CREDIT =
            "Dear Customer, Acct XXX318 credited with INR 5,000.00 on 05/11/26 "
                    + "from EXAMPLE PAYEE; UPI:123456789012. Bal INR 2,13,905.44-CanaraBank";

    /** A genuine purchase on the card, which must survive untouched. */
    private static final String CARD_SPEND =
            "INR 1,499.00 spent on Axis Bank Card no. XX7310 at EXAMPLE STORE "
                    + "on 03-12-26. Not you? SMS BLOCK 7310";

    private AppDatabase db;
    private ExpenseDao expenses;
    private AccountRegistry accounts;

    @Before
    public void openDatabase() {
        db = Room.inMemoryDatabaseBuilder(
                        ApplicationProvider.getApplicationContext(), AppDatabase.class)
                .allowMainThreadQueries()
                .build();
        expenses = db.expenseDao();
        accounts = new AccountRegistry(db.myAccountDao(), db.appSettingDao());
    }

    @After
    public void closeDatabase() {
        db.close();
    }

    /** Both banks, Canara by alias because it does not send over DLT. */
    private static SenderLookup senders() {
        Map<String, String> aliases = new LinkedHashMap<>();
        aliases.put("CANARABANK", "CANBNK");
        aliases.put("CANARA BANK", "CANBNK");
        aliases.put("CANARA", "CANBNK");
        return SenderLookup.withAliases(Arrays.asList("AXISBK", "CANBNK"), aliases);
    }

    private SmsScanner scannerWith(TransferRules rules) {
        return new SmsScanner(
                new MessageFilter(senders()),
                ParserRegistry.withDefaults(),
                expenses,
                db.reviewItemDao(),
                db.scanStateDao(),
                IST,
                new TransferClassifier(rules, new DaoExpenseLookup(expenses)));
    }

    private static MatrixCursor inbox(Object[]... rows) {
        MatrixCursor cursor = new MatrixCursor(SmsScanner.PROJECTION);
        for (Object[] row : rows) {
            cursor.addRow(row);
        }
        return cursor;
    }

    private static Object[] row(long id, String sender, long date, String body) {
        return new Object[]{id, sender, date, body};
    }

    /** The two accounts, registered the way the user registers their own. */
    private TransferRules registerBothAccounts() {
        accounts.addAccount("XX4903", "Example first bank", NOON);
        accounts.addAccount("XXX318", "Example second bank", NOON);
        accounts.addCard("XX7310", "Example card", NOON);
        return accounts.snapshot();
    }

    @Test
    public void bothFixturesParseAtAll() {
        // Guards the rest of this class: a fixture that stopped parsing would
        // otherwise look like transfer detection working.
        ScanResult result = scannerWith(TransferRules.empty()).process(inbox(
                row(1, AXIS, NOON, AXIS_DEBIT),
                row(2, CANARA, NOON + MINUTE, CANARA_CREDIT)));

        assertEquals("both legs must parse", 2, result.stored);
        assertEquals(0, result.reviewed);
    }

    @Test
    public void aMatchedPair_producesNoSpending() {
        ScanResult result = scannerWith(registerBothAccounts()).process(inbox(
                row(1, AXIS, NOON, AXIS_DEBIT),
                row(2, CANARA, NOON + MINUTE, CANARA_CREDIT)));

        assertEquals(2, result.stored);
        assertEquals("both legs are transfers", 2, result.excluded);
        assertEquals("nothing was spent", 0, expenses.countSpending());

        for (Expense stored : expenses.getAllOnce()) {
            assertEquals(TxnKind.TRANSFER, stored.kind);
            assertNotNull("the reason must be stored, not just the verdict",
                    stored.transferReason);
        }
    }

    @Test
    public void theSecondLegNamesTheFirst_soBothCanBeAudited() {
        scannerWith(registerBothAccounts()).process(inbox(
                row(1, AXIS, NOON, AXIS_DEBIT),
                row(2, CANARA, NOON + MINUTE, CANARA_CREDIT)));

        List<Expense> stored = expenses.getAllOnce();
        Expense debit = stored.get(0).direction == Direction.DEBIT ? stored.get(0) : stored.get(1);
        Expense credit = stored.get(0).direction == Direction.CREDIT ? stored.get(0) : stored.get(1);

        assertEquals(Long.valueOf(debit.id), credit.matchedExpenseId);
        assertTrue("the reference is what matched them",
                credit.transferReason.contains("123456789012"));
        assertTrue("and the earlier leg was corrected too",
                debit.transferReason.contains("123456789012"));
    }

    @Test
    public void theLegsPairEvenWhenTheCreditArrivesOnALaterScan() {
        // The realistic case: the debit is stored, the credit alert lags.
        SmsScanner scanner = scannerWith(registerBothAccounts());
        scanner.process(inbox(row(1, AXIS, NOON, AXIS_DEBIT)));

        assertEquals("the lone debit looks like spending at first",
                1, expenses.countSpending());

        // A fresh classifier, as the repository builds one per scan.
        scannerWith(accounts.snapshot())
                .process(inbox(row(2, CANARA, NOON + 3 * 24 * 60 * MINUTE, CANARA_CREDIT)));

        assertEquals("and stops once its pair turns up", 0, expenses.countSpending());
    }

    @Test
    public void withoutRegisteredAccounts_thePairStaysTwoExpenses() {
        ScanResult result = scannerWith(TransferRules.empty()).process(inbox(
                row(1, AXIS, NOON, AXIS_DEBIT),
                row(2, CANARA, NOON + MINUTE, CANARA_CREDIT)));

        assertEquals(0, result.excluded);
        assertEquals("the app must not guess whose accounts these are",
                2, expenses.countSpending());
    }

    @Test
    public void aCardPurchase_isNeverATransfer() {
        scannerWith(registerBothAccounts()).process(inbox(
                row(1, AXIS, NOON, CARD_SPEND)));

        assertEquals(1, expenses.countSpending());
        assertEquals(TxnKind.EXPENSE, expenses.getAllOnce().get(0).kind);
    }

    @Test
    public void aRescanOfTheMatchedPair_changesNothing() {
        TransferRules rules = registerBothAccounts();
        Object[][] rows = {
                row(1, AXIS, NOON, AXIS_DEBIT),
                row(2, CANARA, NOON + MINUTE, CANARA_CREDIT)};

        scannerWith(rules).process(inbox(rows));
        ScanResult again = scannerWith(accounts.snapshot()).process(inbox(rows));

        assertEquals(0, again.stored);
        assertEquals(2, again.duplicates);
        assertEquals(2, expenses.getAllOnce().size());
        assertEquals(0, expenses.countSpending());
    }

    @Test
    public void aCreditNamingTheAccountHolder_isATransferWithNoPair() {
        accounts.addAccount("XXX318", "Example second bank", NOON);
        accounts.setSelfName("Example Accountholder");

        String selfCredit = CANARA_CREDIT.replace(
                "from EXAMPLE PAYEE;", "from EXAMPLE ACCOUN;");

        ScanResult result = scannerWith(accounts.snapshot())
                .process(inbox(row(1, CANARA, NOON, selfCredit)));

        assertEquals(1, result.stored);
        assertEquals(1, result.excluded);
        assertEquals("counterparty is the account holder",
                expenses.getAllOnce().get(0).transferReason);
    }

    @Test
    public void theScanLineReportsExcludedRowsSeparately() {
        ScanResult result = scannerWith(registerBothAccounts()).process(inbox(
                row(1, AXIS, NOON, AXIS_DEBIT),
                row(2, CANARA, NOON + MINUTE, CANARA_CREDIT)));

        assertTrue(result.toString(), result.toString().contains("2 excluded"));
    }
}
