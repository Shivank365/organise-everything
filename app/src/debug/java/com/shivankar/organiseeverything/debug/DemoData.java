package com.shivankar.organiseeverything.debug;

import androidx.annotation.NonNull;

import com.shivankar.organiseeverything.data.Expense;
import com.shivankar.organiseeverything.data.MonthRange;
import com.shivankar.organiseeverything.data.TodoItem;
import com.shivankar.organiseeverything.data.TxnKind;
import com.shivankar.organiseeverything.data.parse.Direction;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * A month of invented spending, for screenshots.
 *
 * <p>The README needs pictures of a populated app, and the only populated app
 * on hand is the author's, holding real bank messages. So this fabricates a
 * month instead: every merchant, amount, account mask and category below is
 * made up, and none of it comes from a real message.
 *
 * <p>Debug builds only — this class is in the debug source set and is not
 * compiled into a release APK at all, so a build installed to use for real
 * cannot insert it by accident.
 *
 * <p>Every row is stamped with {@link #ENTITY_CODE}, which is what lets the
 * demo be removed again without going near a real row.
 *
 * <p>The kinds are set directly rather than run through the classifier. These
 * rows never were messages, so there is nothing to classify; what they
 * demonstrate is how a transfer and a bill payment look once recognised.
 */
public final class DemoData {

    /** Marks a row as fabricated. Removal keys on it. */
    public static final String ENTITY_CODE = "DEMO";

    private static final String FAMILY = "DEMO";

    private DemoData() {
    }

    /**
     * One month of rows, all inside the month containing {@code nowMillis} and
     * none of them in the future.
     *
     * <p>Chosen to exercise what the screenshots need to show: several
     * categories, something uncategorised, money arriving, both legs of an
     * internal transfer, and a card bill payment — so the total visibly
     * differs from the sum of the list.
     */
    @NonNull
    public static List<Expense> expenses(long nowMillis, @NonNull ZoneId zone) {
        MonthRange month = MonthRange.current(nowMillis, zone);

        List<Expense> rows = new ArrayList<>();
        int n = 0;

        // Spending, oldest first. Days are clamped to today, so a demo
        // inserted on the 2nd of a month does not claim to see the future.
        rows.add(spend(++n, day(month, 1, 9, 12, nowMillis, zone),
                "Green Basket Grocers", 184_750L, "Groceries"));
        rows.add(spend(++n, day(month, 2, 8, 40, nowMillis, zone),
                "Daily Chai Stall", 4_000L, "Eating out"));
        rows.add(spend(++n, day(month, 3, 19, 5, nowMillis, zone),
                "City Metro Card", 50_000L, "Travel"));
        rows.add(spend(++n, day(month, 5, 13, 22, nowMillis, zone),
                "Corner Pharmacy", 62_500L, "Health"));
        rows.add(spend(++n, day(month, 6, 21, 18, nowMillis, zone),
                "Film Tickets", 76_000L, "Eating out"));
        rows.add(spend(++n, day(month, 8, 11, 2, nowMillis, zone),
                "Green Basket Grocers", 97_300L, "Groceries"));
        rows.add(spend(++n, day(month, 9, 17, 45, nowMillis, zone),
                "Second-hand Book Shop", 34_900L, null));
        rows.add(spend(++n, day(month, 11, 10, 30, nowMillis, zone),
                "Electricity Board", 213_400L, "Bills"));
        rows.add(spend(++n, day(month, 12, 20, 8, nowMillis, zone),
                "Mobile Recharge", 29_900L, "Bills"));

        // Money arriving, which the summary reports apart from spending.
        Expense salary = base(++n, day(month, 1, 6, 30, nowMillis, zone));
        salary.direction = Direction.CREDIT;
        salary.amountPaise = 18_450_000L;
        salary.counterparty = "Example Employer Payroll";
        salary.accountMask = "XX4903";
        rows.add(salary);

        // Both legs of one internal transfer. Neither counts.
        Expense transferOut = base(++n, day(month, 4, 10, 2, nowMillis, zone));
        transferOut.direction = Direction.DEBIT;
        transferOut.amountPaise = 2_500_000L;
        transferOut.counterparty = "Own savings account";
        transferOut.accountMask = "XX4903";
        transferOut.reference = "409912345678";
        transferOut.kind = TxnKind.TRANSFER;
        transferOut.transferReason = "UPI reference 409912345678 on both legs";
        rows.add(transferOut);

        Expense transferIn = base(++n, day(month, 4, 10, 3, nowMillis, zone));
        transferIn.direction = Direction.CREDIT;
        transferIn.amountPaise = 2_500_000L;
        transferIn.counterparty = "Own savings account";
        transferIn.accountMask = "XXX318";
        transferIn.reference = "409912345678";
        transferIn.kind = TxnKind.TRANSFER;
        transferIn.transferReason = "UPI reference 409912345678 on both legs";
        rows.add(transferIn);

        // A card bill, whose spends were already counted when they happened.
        Expense bill = base(++n, day(month, 7, 15, 0, nowMillis, zone));
        bill.direction = Direction.DEBIT;
        bill.amountPaise = 1_342_600L;
        bill.counterparty = "Payment to card XX7310";
        bill.accountMask = "XX4903";
        bill.kind = TxnKind.BILL_PAYMENT;
        bill.transferReason = "settles own card ending 7310";
        rows.add(bill);

        return rows;
    }

    /** Titles are distinctive so removal by title cannot take a real item. */
    @NonNull
    public static List<String> todoTitles() {
        return Arrays.asList(
                "Demo: renew the car insurance",
                "Demo: book a dentist appointment",
                "Demo: return the library books",
                "Demo: pay the water bill");
    }

    @NonNull
    public static List<TodoItem> todos(long nowMillis) {
        List<TodoItem> items = new ArrayList<>();
        List<String> titles = todoTitles();
        for (int i = 0; i < titles.size(); i++) {
            TodoItem item = new TodoItem();
            item.title = titles.get(i);
            // One already ticked off, so the screenshot shows both states.
            item.done = i == titles.size() - 1;
            item.createdAt = nowMillis - (long) i * 3_600_000L;
            items.add(item);
        }
        return items;
    }

    private static Expense spend(int n, long occurredAt, String merchant,
                                 long paise, String category) {
        Expense expense = base(n, occurredAt);
        expense.direction = Direction.DEBIT;
        expense.amountPaise = paise;
        expense.counterparty = merchant;
        expense.accountMask = "XX7310";
        expense.category = category;
        return expense;
    }

    private static Expense base(int n, long occurredAt) {
        Expense expense = new Expense();
        // Fixed keys, so inserting the demo twice stores it once: the unique
        // index rejects the second attempt exactly as it does a re-read.
        expense.dedupeKey = "demo:" + n;
        expense.occurredAt = occurredAt;
        expense.entityCode = ENTITY_CODE;
        expense.family = FAMILY;
        expense.kind = TxnKind.EXPENSE;
        return expense;
    }

    /** The last day the fixture is written for. Rows are spread over 1..this. */
    private static final int NOMINAL_DAYS = 12;

    /**
     * The nominal day and time, moved into the part of the month that has
     * actually happened, and then clamped to {@code nowMillis}.
     *
     * <p>Two separate corrections, and both are needed. The spread keeps the
     * rows looking like a month of spending whatever day the demo is inserted
     * on — clamping alone piled every later row onto the same minute, which
     * in a screenshot looks like a bug in the app rather than a quirk of the
     * fixture. The clamp then catches the remaining case: a row written for
     * the evening, inserted in the morning, would otherwise be dated later
     * today, and a list showing spending that has not happened yet looks
     * broken for the same reason.
     */
    private static long day(MonthRange month, int nominalDay,
                            int hour, int minute, long nowMillis, ZoneId zone) {
        int today = ZonedDateTime.ofInstant(
                java.time.Instant.ofEpochMilli(nowMillis), zone).getDayOfMonth();

        int spread = today <= 1
                ? 1
                : 1 + Math.round((nominalDay - 1) * (today - 1) / (float) (NOMINAL_DAYS - 1));
        int dayOfMonth = Math.max(1, Math.min(spread, today));

        LocalDateTime when = month.month.atDay(dayOfMonth).atTime(hour, minute);
        long millis = ZonedDateTime.of(when, zone).toInstant().toEpochMilli();
        return Math.min(millis, nowMillis);
    }
}
