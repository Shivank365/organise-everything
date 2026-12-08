package com.shivankar.organiseeverything.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.shivankar.organiseeverything.data.parse.Direction;

import org.junit.Test;

import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * The month total.
 *
 * <p>The first test is this phase's exit criterion: a transfer between the
 * user's own accounts and a credit-card bill payment are both outside the
 * total. Every amount here is invented.
 */
public class MonthlySummaryTest {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static final YearMonth NOVEMBER = YearMonth.of(2026, 11);

    private static MonthRange november() {
        return MonthRange.of(NOVEMBER, IST);
    }

    private static long at(String isoLocal) {
        return ZonedDateTime.of(LocalDateTime.parse(isoLocal), IST).toInstant().toEpochMilli();
    }

    private static Expense row(TxnKind kind, Direction direction, long paise,
                               String category, String isoLocal) {
        Expense e = new Expense();
        e.kind = kind;
        e.direction = direction;
        e.amountPaise = paise;
        e.category = category;
        e.occurredAt = at(isoLocal);
        return e;
    }

    private static Expense spend(long paise, String category, String isoLocal) {
        return row(TxnKind.EXPENSE, Direction.DEBIT, paise, category, isoLocal);
    }

    // --- the exit criterion ---------------------------------------------------

    @Test
    public void theMonthTotalExcludesTransfersAndBillPayments() {
        List<Expense> rows = Arrays.asList(
                spend(149_900L, "Shopping", "2026-11-03T12:00:00"),
                spend(50_000L, "Groceries", "2026-11-04T09:30:00"),
                row(TxnKind.TRANSFER, Direction.DEBIT, 500_000L, null, "2026-11-05T10:02:11"),
                row(TxnKind.TRANSFER, Direction.CREDIT, 500_000L, null, "2026-11-05T10:03:00"),
                row(TxnKind.BILL_PAYMENT, Direction.DEBIT, 800_000L, null, "2026-11-06T11:30:00"));

        MonthlySummary summary = MonthlySummary.of(rows, november());

        assertEquals("only the two real purchases count", 199_900L, summary.spentPaise);
        assertEquals(3, summary.excludedCount);
        assertEquals("the two excluded debits", 1_300_000L, summary.excludedPaise);
        assertEquals("what the total would have said", 1_499_900L,
                summary.spentIfNothingExcluded());
    }

    @Test
    public void aTransferCreditIsNotCountedAsMoneyReceived() {
        List<Expense> rows = Arrays.asList(
                row(TxnKind.TRANSFER, Direction.CREDIT, 500_000L, null, "2026-11-05T10:03:00"),
                row(TxnKind.EXPENSE, Direction.CREDIT, 10_751_618L, null, "2026-11-01T06:00:00"));

        MonthlySummary summary = MonthlySummary.of(rows, november());

        assertEquals("salary only", 10_751_618L, summary.receivedPaise);
        assertEquals(0L, summary.spentPaise);
    }

    @Test
    public void anExcludedCreditIsCountedInTheRowsButNotInTheMoney() {
        // excludedPaise answers "what would the spending total have been", so
        // only debits belong in it, while the row count still reports both legs.
        List<Expense> rows = Collections.singletonList(
                row(TxnKind.TRANSFER, Direction.CREDIT, 500_000L, null, "2026-11-05T10:03:00"));

        MonthlySummary summary = MonthlySummary.of(rows, november());

        assertEquals(1, summary.excludedCount);
        assertEquals(0L, summary.excludedPaise);
    }

    // --- the month window -----------------------------------------------------

    @Test
    public void rowsOutsideTheMonthAreIgnored() {
        List<Expense> rows = Arrays.asList(
                spend(100_000L, null, "2026-10-31T23:59:59"),
                spend(200_000L, null, "2026-11-01T00:00:00"),
                spend(400_000L, null, "2026-11-30T23:59:59"),
                spend(800_000L, null, "2026-12-01T00:00:00"));

        MonthlySummary summary = MonthlySummary.of(rows, november());

        assertEquals("the two inside November", 600_000L, summary.spentPaise);
        assertEquals(2, summary.countedCount);
    }

    @Test
    public void handingItAnUnfilteredListCannotInflateTheTotal() {
        List<Expense> wholeYear = new ArrayList<>();
        for (int month = 1; month <= 12; month++) {
            wholeYear.add(spend(100_000L, null,
                    String.format("2026-%02d-15T12:00:00", month)));
        }

        assertEquals(100_000L, MonthlySummary.of(wholeYear, november()).spentPaise);
    }

    @Test
    public void aNullRowIsSkippedRatherThanThrowing() {
        List<Expense> rows = Arrays.asList(spend(100_000L, null, "2026-11-03T12:00:00"), null);

        assertEquals(100_000L, MonthlySummary.of(rows, november()).spentPaise);
    }

    // --- categories -----------------------------------------------------------

    @Test
    public void spendingIsGroupedByCategory_largestFirst() {
        // Deliberately arranged so the single largest row is NOT in the
        // largest category: the sort has to happen after the grouping, and
        // a sort of the rows themselves would put Shopping first.
        List<Expense> rows = Arrays.asList(
                spend(80_000L, "Groceries", "2026-11-03T12:00:00"),
                spend(149_900L, "Shopping", "2026-11-04T12:00:00"),
                spend(90_000L, "Groceries", "2026-11-05T12:00:00"));

        List<CategoryTotal> categories = MonthlySummary.of(rows, november()).categories;

        assertEquals(2, categories.size());
        assertEquals("Groceries", categories.get(0).category);
        assertEquals(170_000L, categories.get(0).totalPaise);
        assertEquals(2, categories.get(0).count);
        assertEquals("Shopping", categories.get(1).category);
        assertEquals(149_900L, categories.get(1).totalPaise);
    }

    @Test
    public void categoriesAreMatchedIgnoringCaseAndStraySpace() {
        List<Expense> rows = Arrays.asList(
                spend(50_000L, "Groceries", "2026-11-03T12:00:00"),
                spend(50_000L, " groceries ", "2026-11-04T12:00:00"),
                spend(50_000L, "GROCERIES", "2026-11-05T12:00:00"));

        List<CategoryTotal> categories = MonthlySummary.of(rows, november()).categories;

        assertEquals("one category, not three", 1, categories.size());
        assertEquals("shown as it was first typed", "Groceries", categories.get(0).category);
        assertEquals(150_000L, categories.get(0).totalPaise);
    }

    @Test
    public void innerWhitespaceIsCollapsed() {
        List<Expense> rows = Arrays.asList(
                spend(50_000L, "Eating out", "2026-11-03T12:00:00"),
                spend(50_000L, "Eating   out", "2026-11-04T12:00:00"));

        assertEquals(1, MonthlySummary.of(rows, november()).categories.size());
    }

    @Test
    public void uncategorisedSpendingIsItsOwnBucket() {
        List<Expense> rows = Arrays.asList(
                spend(50_000L, null, "2026-11-03T12:00:00"),
                spend(60_000L, "   ", "2026-11-04T12:00:00"),
                spend(10_000L, "Groceries", "2026-11-05T12:00:00"));

        List<CategoryTotal> categories = MonthlySummary.of(rows, november()).categories;

        assertEquals(2, categories.size());
        assertNull("null and blank are the same bucket", categories.get(0).category);
        assertTrue(categories.get(0).isUncategorised());
        assertEquals(110_000L, categories.get(0).totalPaise);
    }

    @Test
    public void creditsAreNotBrokenDownByCategory() {
        // The breakdown answers "where did the money go", so money arriving
        // has no place in it.
        List<Expense> rows = Arrays.asList(
                row(TxnKind.EXPENSE, Direction.CREDIT, 10_751_618L, "Salary", "2026-11-01T06:00:00"),
                spend(50_000L, "Groceries", "2026-11-03T12:00:00"));

        List<CategoryTotal> categories = MonthlySummary.of(rows, november()).categories;

        assertEquals(1, categories.size());
        assertEquals("Groceries", categories.get(0).category);
    }

    @Test
    public void excludedRowsDoNotAppearInTheBreakdown() {
        List<Expense> rows = Arrays.asList(
                spend(50_000L, "Groceries", "2026-11-03T12:00:00"),
                row(TxnKind.BILL_PAYMENT, Direction.DEBIT, 800_000L, "Groceries",
                        "2026-11-06T11:30:00"));

        List<CategoryTotal> categories = MonthlySummary.of(rows, november()).categories;

        assertEquals(1, categories.size());
        assertEquals("a miscategorised bill payment must not swell a category",
                50_000L, categories.get(0).totalPaise);
    }

    @Test
    public void tiesKeepTheOrderTheyWereMetIn() {
        List<Expense> rows = Arrays.asList(
                spend(50_000L, "Alpha", "2026-11-03T12:00:00"),
                spend(50_000L, "Beta", "2026-11-04T12:00:00"));

        List<CategoryTotal> categories = MonthlySummary.of(rows, november()).categories;

        assertEquals("Alpha", categories.get(0).category);
        assertEquals("Beta", categories.get(1).category);
    }

    // --- empties --------------------------------------------------------------

    @Test
    public void anEmptyMonthIsEmpty() {
        MonthlySummary summary = MonthlySummary.of(Collections.emptyList(), november());

        assertTrue(summary.isEmpty());
        assertEquals(0L, summary.spentPaise);
        assertTrue(summary.categories.isEmpty());
    }

    @Test
    public void aMonthOfNothingButTransfersIsNotEmpty() {
        List<Expense> rows = Collections.singletonList(
                row(TxnKind.TRANSFER, Direction.DEBIT, 500_000L, null, "2026-11-05T10:02:11"));

        MonthlySummary summary = MonthlySummary.of(rows, november());

        assertFalse("there is something to see, it just is not spending", summary.isEmpty());
        assertEquals(0L, summary.spentPaise);
    }

    @Test
    public void emptyFactoryCarriesItsMonth() {
        MonthlySummary summary = MonthlySummary.empty(november());

        assertEquals(NOVEMBER, summary.range.month);
        assertTrue(summary.isEmpty());
    }

    @Test
    public void theCategoryListCannotBeModifiedByItsCaller() {
        MonthlySummary summary = MonthlySummary.of(
                Collections.singletonList(spend(50_000L, "Groceries", "2026-11-03T12:00:00")),
                november());

        try {
            summary.categories.add(new CategoryTotal("Injected", 1L, 1));
            throw new AssertionError("the breakdown must not be editable from outside");
        } catch (UnsupportedOperationException expected) {
            // what should happen
        }
    }
}
