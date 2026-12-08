package com.shivankar.organiseeverything.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;

import com.shivankar.organiseeverything.data.parse.Direction;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.List;

/** The queries transfer detection runs, against a real in-memory database. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class ExpenseDaoTransferTest {

    private static final long NOON = 1_800_000_000_000L;
    private static final long MINUTE = 60_000L;

    private AppDatabase db;
    private ExpenseDao dao;

    @Before
    public void openDatabase() {
        db = Room.inMemoryDatabaseBuilder(
                        ApplicationProvider.getApplicationContext(), AppDatabase.class)
                .allowMainThreadQueries()
                .build();
        dao = db.expenseDao();
    }

    @After
    public void closeDatabase() {
        db.close();
    }

    private long insert(String key, Direction direction, long paise,
                        String mask, String reference, long occurredAt) {
        Expense e = new Expense();
        e.dedupeKey = key;
        e.direction = direction;
        e.amountPaise = paise;
        e.accountMask = mask;
        e.reference = reference;
        e.occurredAt = occurredAt;
        e.entityCode = "EXAMPL";
        e.family = "EXAMPLE";
        return dao.insertIgnoringDuplicate(e);
    }

    @Test
    public void newRowsDefaultToSpending() {
        long id = insert("a", Direction.DEBIT, 500_000L, "XX4903", null, NOON);

        assertEquals(TxnKind.EXPENSE, dao.findByKey("a").kind);
        assertEquals(1, dao.countSpending());
        assertTrue(id > 0);
    }

    @Test
    public void findByReference_returnsBothLegs() {
        insert("debit", Direction.DEBIT, 500_000L, "XX4903", "123456789012", NOON);
        insert("credit", Direction.CREDIT, 500_000L, "XXX318", "123456789012", NOON + MINUTE);
        insert("other", Direction.DEBIT, 124_950L, "XX7310", "999999999999", NOON);

        List<Expense> hits = dao.findByReference("123456789012");

        assertEquals(2, hits.size());
    }

    @Test
    public void findByReference_isExactAndNotAPrefixMatch() {
        insert("debit", Direction.DEBIT, 500_000L, "XX4903", "123456789012", NOON);

        assertTrue(dao.findByReference("1234567890").isEmpty());
    }

    @Test
    public void findInWindow_filtersOnAmountDirectionAndTime() {
        insert("inside", Direction.CREDIT, 500_000L, "XXX318", null, NOON + 5 * MINUTE);
        insert("wrongWay", Direction.DEBIT, 500_000L, "XXX318", null, NOON + 5 * MINUTE);
        insert("wrongAmount", Direction.CREDIT, 499_900L, "XXX318", null, NOON + 5 * MINUTE);
        insert("tooLate", Direction.CREDIT, 500_000L, "XXX318", null, NOON + 120 * MINUTE);

        List<Expense> hits = dao.findInWindow(
                500_000L, Direction.CREDIT, NOON - 60 * MINUTE, NOON + 60 * MINUTE);

        assertEquals(1, hits.size());
        assertEquals("inside", hits.get(0).dedupeKey);
    }

    @Test
    public void markKind_movesARowOutOfSpending() {
        long id = insert("debit", Direction.DEBIT, 500_000L, "XX4903", "123456789012", NOON);

        dao.markKind(id, TxnKind.TRANSFER, "UPI reference 123456789012 on both legs", 42L);

        Expense stored = dao.findByKey("debit");
        assertEquals(TxnKind.TRANSFER, stored.kind);
        assertEquals("UPI reference 123456789012 on both legs", stored.transferReason);
        assertEquals(Long.valueOf(42L), stored.matchedExpenseId);
        assertEquals("a transfer must not be counted as spending", 0, dao.countSpending());
    }

    @Test
    public void markKind_leavesOtherRowsAlone() {
        long first = insert("one", Direction.DEBIT, 500_000L, "XX4903", null, NOON);
        insert("two", Direction.DEBIT, 124_950L, "XX7310", null, NOON);

        dao.markKind(first, TxnKind.TRANSFER, "test", null);

        assertEquals(TxnKind.EXPENSE, dao.findByKey("two").kind);
        assertEquals(1, dao.countSpending());
    }

    @Test
    public void billPaymentsAreNotSpendingEither() {
        long id = insert("bill", Direction.DEBIT, 1_499_00L, "XX4903", null, NOON);

        dao.markKind(id, TxnKind.BILL_PAYMENT, "settles own card ending 7310", null);

        assertEquals(0, dao.countSpending());
        assertNull(dao.findByKey("bill").matchedExpenseId);
    }

    @Test
    public void aNullReference_doesNotMatchAReferenceQuery() {
        insert("noRef", Direction.DEBIT, 500_000L, "XX4903", null, NOON);

        assertTrue(dao.findByReference("123456789012").isEmpty());
    }
}
