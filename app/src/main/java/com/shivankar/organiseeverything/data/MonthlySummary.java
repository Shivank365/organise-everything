package com.shivankar.organiseeverything.data;

import androidx.annotation.NonNull;

import com.shivankar.organiseeverything.data.parse.Direction;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * One month's totals.
 *
 * <p>This is where the phase's promise is kept: {@link #spentPaise} counts
 * only rows of kind {@link TxnKind#EXPENSE}, so a transfer between the user's
 * own accounts and a credit-card bill payment are both outside the total. The
 * rule lives here, once, as plain Java — not as a {@code WHERE} clause
 * repeated across several queries, where one copy could quietly disagree with
 * the others and no test would notice.
 *
 * <p>Computed from the month's rows rather than by {@code SUM} in SQL. The
 * month's rows are already being read to draw the list, a single user's month
 * is a few hundred of them, and in exchange the arithmetic is testable without
 * a database.
 *
 * <p>What was excluded is kept and shown rather than silently dropped: a total
 * that quietly ignores money is indistinguishable from a total that is wrong.
 */
public final class MonthlySummary {

    @NonNull
    public final MonthRange range;

    /** Spending: debits that count. The number the phase exists to get right. */
    public final long spentPaise;

    /** Credits that count — salary, refunds, anything that is not an internal move. */
    public final long receivedPaise;

    /** Debits deliberately left out: transfers and bill payments. */
    public final long excludedPaise;

    public final int excludedCount;

    public final int countedCount;

    /** Spending by category, largest first. Uncategorised is a bucket like any other. */
    @NonNull
    public final List<CategoryTotal> categories;

    private MonthlySummary(@NonNull MonthRange range,
                           long spentPaise,
                           long receivedPaise,
                           long excludedPaise,
                           int excludedCount,
                           int countedCount,
                           @NonNull List<CategoryTotal> categories) {
        this.range = range;
        this.spentPaise = spentPaise;
        this.receivedPaise = receivedPaise;
        this.excludedPaise = excludedPaise;
        this.excludedCount = excludedCount;
        this.countedCount = countedCount;
        this.categories = Collections.unmodifiableList(categories);
    }

    @NonNull
    public static MonthlySummary empty(@NonNull MonthRange range) {
        return new MonthlySummary(range, 0L, 0L, 0L, 0, 0, new ArrayList<>());
    }

    /**
     * Sums the rows that fall inside {@code range}.
     *
     * <p>Rows outside the range are ignored rather than trusted, so handing
     * this an unfiltered list cannot inflate a month's total.
     */
    @NonNull
    public static MonthlySummary of(@NonNull List<Expense> rows, @NonNull MonthRange range) {
        long spent = 0L;
        long received = 0L;
        long excluded = 0L;
        int excludedCount = 0;
        int countedCount = 0;

        // Insertion ordered, then sorted: two categories with the same total
        // keep a stable order instead of shuffling between redraws. Keyed on
        // the folded form, holding the first spelling met for display.
        Map<String, Bucket> byCategory = new LinkedHashMap<>();

        for (Expense row : rows) {
            if (row == null || !range.contains(row.occurredAt)) {
                continue;
            }
            if (row.kind != TxnKind.EXPENSE) {
                excludedCount++;
                if (row.direction == Direction.DEBIT) {
                    excluded += row.amountPaise;
                }
                continue;
            }

            countedCount++;
            if (row.direction == Direction.CREDIT) {
                received += row.amountPaise;
                continue;
            }

            spent += row.amountPaise;
            String display = normalise(row.category);
            String key = display.toLowerCase(Locale.ROOT);
            Bucket bucket = byCategory.get(key);
            if (bucket == null) {
                byCategory.put(key, new Bucket(display, row.amountPaise));
            } else {
                bucket.totalPaise += row.amountPaise;
                bucket.count++;
            }
        }

        List<CategoryTotal> categories = new ArrayList<>(byCategory.size());
        for (Bucket bucket : byCategory.values()) {
            categories.add(new CategoryTotal(
                    bucket.display.isEmpty() ? null : bucket.display,
                    bucket.totalPaise,
                    bucket.count));
        }
        // Largest first; ties keep the order they were met in.
        Collections.sort(categories, (a, b) -> Long.compare(b.totalPaise, a.totalPaise));

        return new MonthlySummary(range, spent, received, excluded,
                excludedCount, countedCount, categories);
    }

    public boolean isEmpty() {
        return countedCount == 0 && excludedCount == 0;
    }

    /**
     * What the total would have said had transfers been counted. Kept because
     * it is the honest measure of what this phase is worth.
     */
    public long spentIfNothingExcluded() {
        return spentPaise + excludedPaise;
    }

    /** One category, accumulating. */
    private static final class Bucket {

        /** The first spelling met, which is what gets shown. */
        @NonNull
        final String display;

        long totalPaise;
        int count;

        Bucket(@NonNull String display, long firstAmount) {
            this.display = display;
            this.totalPaise = firstAmount;
            this.count = 1;
        }
    }

    /**
     * Trimmed and inner whitespace collapsed. Together with the folded key
     * this makes "Groceries", "groceries " and "Groceries" one category
     * rather than three, while the list still shows it spelt as typed.
     */
    @NonNull
    private static String normalise(@androidx.annotation.Nullable String category) {
        if (category == null) {
            return "";
        }
        return category.trim().replaceAll("\\s+", " ");
    }

    @NonNull
    @Override
    public String toString() {
        return String.format(Locale.ROOT,
                "%s spent=%d received=%d excluded=%d(%d rows) categories=%d",
                range.month, spentPaise, receivedPaise, excludedPaise,
                excludedCount, categories.size());
    }
}
