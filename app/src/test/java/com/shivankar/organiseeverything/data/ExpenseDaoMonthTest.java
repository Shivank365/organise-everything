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

import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;

/** The month window and the category column, against a real database. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class ExpenseDaoMonthTest {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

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

    private static long at(String isoLocal) {
        return ZonedDateTime.of(LocalDateTime.parse(isoLocal), IST).toInstant().toEpochMilli();
    }

    private long insert(String key, long paise, String isoLocal, String category) {
        Expense e = new Expense();
        e.dedupeKey = key;
        e.direction = Direction.DEBIT;
        e.amountPaise = paise;
        e.occurredAt = at(isoLocal);
        e.category = category;
        e.entityCode = "EXAMPL";
        e.family = "EXAMPLE";
        return dao.insertIgnoringDuplicate(e);
    }

    private static MonthRange november() {
        return MonthRange.of(YearMonth.of(2026, 11), IST);
    }

    @Test
    public void findBetween_takesTheStartAndNotTheEnd() {
        insert("before", 100_000L, "2026-10-31T23:59:59", null);
        insert("first", 200_000L, "2026-11-01T00:00:00", null);
        insert("last", 300_000L, "2026-11-30T23:59:59", null);
        insert("after", 400_000L, "2026-12-01T00:00:00", null);

        MonthRange november = november();
        List<Expense> rows = dao.findBetween(november.startMillis, november.endMillis);

        assertEquals(2, rows.size());
        assertEquals("newest first", "last", rows.get(0).dedupeKey);
        assertEquals("first", rows.get(1).dedupeKey);
    }

    @Test
    public void everyRowFallsInExactlyOneMonth() {
        insert("boundary", 100_000L, "2026-11-01T00:00:00", null);

        MonthRange november = november();
        MonthRange october = november.previous();

        assertEquals(1, dao.findBetween(november.startMillis, november.endMillis).size());
        assertEquals("midnight on the first must not be counted twice",
                0, dao.findBetween(october.startMillis, october.endMillis).size());
    }

    @Test
    public void setCategory_storesFreeText() {
        long id = insert("a", 100_000L, "2026-11-03T12:00:00", null);

        dao.setCategory(id, "Groceries");

        assertEquals("Groceries", dao.findByKey("a").category);
    }

    @Test
    public void setCategory_acceptsNullToClearIt() {
        long id = insert("a", 100_000L, "2026-11-03T12:00:00", "Groceries");

        dao.setCategory(id, null);

        assertNull(dao.findByKey("a").category);
    }

    @Test
    public void setCategory_touchesOnlyItsOwnRow() {
        long first = insert("a", 100_000L, "2026-11-03T12:00:00", null);
        insert("b", 200_000L, "2026-11-04T12:00:00", null);

        dao.setCategory(first, "Groceries");

        assertNull(dao.findByKey("b").category);
    }

    @Test
    public void aCategoryIsFreeTextAndNeedsNoSetUp() {
        // The whole reason the column is free text: a category the user
        // invents on the spot needs no migration and no enum.
        long id = insert("a", 100_000L, "2026-11-03T12:00:00", null);

        dao.setCategory(id, "Diwali gifts");

        assertEquals("Diwali gifts", dao.findByKey("a").category);
    }

    @Test
    public void monthRangeAndTheQueryAgree() {
        insert("inside", 100_000L, "2026-11-15T12:00:00", null);
        MonthRange november = november();

        List<Expense> rows = dao.findBetween(november.startMillis, november.endMillis);

        assertEquals(1, rows.size());
        assertTrue("the range and the query must mean the same window",
                november.contains(rows.get(0).occurredAt));
    }
}
