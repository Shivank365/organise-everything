package com.shivankar.organiseeverything.debug;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.shivankar.organiseeverything.data.Expense;
import com.shivankar.organiseeverything.data.MonthRange;
import com.shivankar.organiseeverything.data.TodoItem;
import com.shivankar.organiseeverything.data.TxnKind;
import com.shivankar.organiseeverything.data.parse.Direction;

import org.junit.Test;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The fabricated month: it has to be inside the month, and plainly fabricated. */
public class DemoDataTest {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    private static long at(String isoLocal) {
        return ZonedDateTime.of(LocalDateTime.parse(isoLocal), IST).toInstant().toEpochMilli();
    }

    private static final long MID_MONTH = at("2026-11-20T17:16:13");

    @Test
    public void everyRowFallsInsideTheCurrentMonth() {
        MonthRange november = MonthRange.current(MID_MONTH, IST);

        for (Expense row : DemoData.expenses(MID_MONTH, IST)) {
            assertTrue("row at " + row.occurredAt + " escaped the month",
                    november.contains(row.occurredAt));
        }
    }

    @Test
    public void noRowClaimsToBeInTheFuture() {
        for (Expense row : DemoData.expenses(MID_MONTH, IST)) {
            assertTrue("a demo row dated later than now reads as a bug in the app",
                    row.occurredAt <= MID_MONTH);
        }
    }

    @Test
    public void daysAreClampedWhenTheMonthHasBarelyStarted() {
        // Inserted on the 2nd, the rows written for days 5 to 12 have to come
        // back to the 2nd rather than appearing as next week's spending.
        long secondOfMonth = at("2026-11-02T09:00:00");

        for (Expense row : DemoData.expenses(secondOfMonth, IST)) {
            assertTrue(row.occurredAt <= secondOfMonth);
        }
    }

    @Test
    public void everyRowIsMarkedAsDemo() {
        for (Expense row : DemoData.expenses(MID_MONTH, IST)) {
            assertEquals("the marker is what makes removal safe",
                    DemoData.ENTITY_CODE, row.entityCode);
        }
    }

    @Test
    public void dedupeKeysAreFixedAndDistinct() {
        List<Expense> rows = DemoData.expenses(MID_MONTH, IST);
        Set<String> keys = new HashSet<>();
        for (Expense row : rows) {
            assertTrue("duplicate key " + row.dedupeKey, keys.add(row.dedupeKey));
        }
        assertEquals(rows.size(), keys.size());

        // Fixed, not generated: the same keys on a second call are what make
        // inserting the demo twice store it once.
        List<String> again = new ArrayList<>();
        for (Expense row : DemoData.expenses(MID_MONTH + 86_400_000L, IST)) {
            again.add(row.dedupeKey);
        }
        assertTrue(keys.containsAll(again));
    }

    @Test
    public void everyAmountIsPositive() {
        for (Expense row : DemoData.expenses(MID_MONTH, IST)) {
            assertTrue("direction carries the sign, never the amount", row.amountPaise > 0);
        }
    }

    @Test
    public void itContainsBothLegsOfOneTransfer() {
        List<Expense> transfers = new ArrayList<>();
        for (Expense row : DemoData.expenses(MID_MONTH, IST)) {
            if (row.kind == TxnKind.TRANSFER) {
                transfers.add(row);
            }
        }

        assertEquals("a pair, so the screenshot shows both legs", 2, transfers.size());
        assertEquals(transfers.get(0).amountPaise, transfers.get(1).amountPaise);
        assertEquals(transfers.get(0).reference, transfers.get(1).reference);
        assertFalse("opposite directions, or it is not a transfer",
                transfers.get(0).direction == transfers.get(1).direction);
    }

    @Test
    public void itContainsABillPaymentAndMoneyArriving() {
        boolean bill = false;
        boolean credit = false;
        for (Expense row : DemoData.expenses(MID_MONTH, IST)) {
            bill |= row.kind == TxnKind.BILL_PAYMENT;
            credit |= row.kind == TxnKind.EXPENSE && row.direction == Direction.CREDIT;
        }

        assertTrue("the summary's excluded line needs something to report", bill);
        assertTrue("and its received line too", credit);
    }

    @Test
    public void itContainsSomethingUncategorised() {
        boolean uncategorised = false;
        for (Expense row : DemoData.expenses(MID_MONTH, IST)) {
            if (row.kind == TxnKind.EXPENSE
                    && row.direction == Direction.DEBIT
                    && (row.category == null || row.category.trim().isEmpty())) {
                uncategorised = true;
            }
        }

        assertTrue("the breakdown's uncategorised bucket has to appear somewhere",
                uncategorised);
    }

    @Test
    public void everyExcludedRowCarriesItsReason() {
        for (Expense row : DemoData.expenses(MID_MONTH, IST)) {
            if (row.kind != TxnKind.EXPENSE) {
                assertTrue("a row left out of the total must say why",
                        row.transferReason != null && !row.transferReason.isEmpty());
            }
        }
    }

    @Test
    public void todoTitlesAreDistinctAndSelfIdentifying() {
        List<String> titles = DemoData.todoTitles();

        assertEquals(new HashSet<>(titles).size(), titles.size());
        for (String title : titles) {
            assertTrue("removal is by title, so a title must not look like a real one",
                    title.startsWith("Demo: "));
        }
    }

    @Test
    public void oneTodoIsAlreadyDone() {
        int done = 0;
        for (TodoItem item : DemoData.todos(MID_MONTH)) {
            if (item.done) {
                done++;
            }
        }

        assertEquals("the screenshot should show both states", 1, done);
    }

    @Test
    public void todosMatchTheirTitles() {
        List<String> titles = DemoData.todoTitles();
        List<TodoItem> items = DemoData.todos(MID_MONTH);

        assertEquals(titles.size(), items.size());
        for (TodoItem item : items) {
            assertTrue("a to-do the remover cannot find would be left behind",
                    titles.contains(item.title));
        }
    }

    @Test
    public void rowsAreSpreadOverTheMonthSoFar_notPiledOntoToday() {
        // Inserted on the 9th, the fixture's twelve nominal days have to land
        // across the 1st to the 9th. Clamping alone put every later row on the
        // same minute, which in a screenshot looks like a broken app.
        long ninth = at("2026-11-09T01:15:00");

        Set<Long> distinctDays = new HashSet<>();
        for (Expense row : DemoData.expenses(ninth, IST)) {
            distinctDays.add(ZonedDateTime.ofInstant(
                    java.time.Instant.ofEpochMilli(row.occurredAt), IST)
                    .toLocalDate().toEpochDay());
        }

        assertTrue("expected spending across several days, got " + distinctDays.size(),
                distinctDays.size() >= 5);
    }

    @Test
    public void onTheFirstOfTheMonthEverythingLandsOnTheFirst() {
        long first = at("2026-11-01T20:00:00");

        for (Expense row : DemoData.expenses(first, IST)) {
            assertEquals(1, ZonedDateTime.ofInstant(
                    java.time.Instant.ofEpochMilli(row.occurredAt), IST).getDayOfMonth());
            assertTrue(row.occurredAt <= first);
        }
    }
}
