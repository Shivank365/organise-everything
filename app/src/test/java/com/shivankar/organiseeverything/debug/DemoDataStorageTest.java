package com.shivankar.organiseeverything.debug;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;

import com.shivankar.organiseeverything.data.AppDatabase;
import com.shivankar.organiseeverything.data.Expense;
import com.shivankar.organiseeverything.data.MonthRange;
import com.shivankar.organiseeverything.data.MonthlySummary;
import com.shivankar.organiseeverything.data.TodoItem;
import com.shivankar.organiseeverything.data.parse.Direction;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;

/**
 * Inserting and removing the demo, against a real database.
 *
 * <p>The test that matters is {@link #removingTheDemoCannotTouchARealRow()}:
 * this screen exists on a build that may be installed on a phone holding real
 * spending.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class DemoDataStorageTest {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static final long MID_MONTH = ZonedDateTime.of(
            LocalDateTime.parse("2026-11-20T17:16:13"), IST).toInstant().toEpochMilli();

    private AppDatabase db;

    @Before
    public void openDatabase() {
        db = Room.inMemoryDatabaseBuilder(
                        ApplicationProvider.getApplicationContext(), AppDatabase.class)
                .allowMainThreadQueries()
                .build();
    }

    @After
    public void closeDatabase() {
        db.close();
    }

    private int insertDemo() {
        int stored = 0;
        for (Expense expense : DemoData.expenses(MID_MONTH, IST)) {
            if (db.expenseDao().insertIgnoringDuplicate(expense) != -1L) {
                stored++;
            }
        }
        return stored;
    }

    private long insertRealRow() {
        Expense real = new Expense();
        real.dedupeKey = "a-real-message";
        real.direction = Direction.DEBIT;
        real.amountPaise = 149_900L;
        real.occurredAt = MID_MONTH;
        real.entityCode = "AXISBK";
        real.family = "AXIS_CARD";
        real.category = "Shopping";
        return db.expenseDao().insertIgnoringDuplicate(real);
    }

    @Test
    public void insertingTheDemoStoresEveryRow() {
        int expected = DemoData.expenses(MID_MONTH, IST).size();

        assertEquals(expected, insertDemo());
        assertEquals(expected, db.expenseDao().countByEntityCode(DemoData.ENTITY_CODE));
    }

    @Test
    public void insertingTwiceStoresItOnce() {
        insertDemo();
        int secondTime = insertDemo();

        assertEquals("the fixed keys make the unique index do the work", 0, secondTime);
        assertEquals(DemoData.expenses(MID_MONTH, IST).size(), db.expenseDao().count());
    }

    @Test
    public void removingTheDemoCannotTouchARealRow() {
        insertRealRow();
        insertDemo();

        int removed = db.expenseDao().deleteByEntityCode(DemoData.ENTITY_CODE);

        assertEquals(DemoData.expenses(MID_MONTH, IST).size(), removed);
        assertEquals("the real row has to survive", 1, db.expenseDao().count());
        assertNotNull(db.expenseDao().findByKey("a-real-message"));
    }

    @Test
    public void removingTheDemoTwiceIsHarmless() {
        insertDemo();
        db.expenseDao().deleteByEntityCode(DemoData.ENTITY_CODE);

        assertEquals(0, db.expenseDao().deleteByEntityCode(DemoData.ENTITY_CODE));
    }

    @Test
    public void demoTodosGoInAndComeOut_leavingRealOnesAlone() {
        db.todoDao().insert(TodoItem.of("Renew the passport"));
        for (TodoItem item : DemoData.todos(MID_MONTH)) {
            db.todoDao().insert(item);
        }
        assertEquals(1 + DemoData.todoTitles().size(), db.todoDao().getAllOnce().size());

        int removed = db.todoDao().deleteByTitleIn(DemoData.todoTitles());

        assertEquals(DemoData.todoTitles().size(), removed);
        List<TodoItem> left = db.todoDao().getAllOnce();
        assertEquals(1, left.size());
        assertEquals("Renew the passport", left.get(0).title);
    }

    @Test
    public void theDemoMonthAddsUpToWhatTheScreenshotShouldShow() {
        insertDemo();
        MonthRange november = MonthRange.current(MID_MONTH, IST);

        MonthlySummary summary = MonthlySummary.of(
                db.expenseDao().findBetween(november.startMillis, november.endMillis), november);

        assertTrue("there should be something to look at", summary.spentPaise > 0);
        assertEquals("the transfer pair and the card bill", 3, summary.excludedCount);
        assertTrue("and money arriving, to fill the received line",
                summary.receivedPaise > 0);
        assertTrue("several categories, or the breakdown is pointless",
                summary.categories.size() >= 4);
        assertTrue("the excluded total must be worth showing",
                summary.spentIfNothingExcluded() > summary.spentPaise);
    }
}
