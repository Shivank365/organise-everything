package com.shivankar.organiseeverything.data.parse;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;

import java.util.OptionalLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses rupee amounts out of bank SMS.
 *
 * <p>Amounts are held as <b>paise in a long</b>, never as a floating-point
 * value: {@code 0.1 + 0.2} is not {@code 0.3} in binary floating point, and an
 * expense total that is wrong by a paisa is a bug report waiting to happen.
 *
 * <p>Indian digit grouping is the reason this cannot be a one-line call to
 * {@code NumberFormat}: {@code 1,00,000} groups the last three digits and then
 * pairs, so a western-locale parse either fails or silently reads it as 1000.
 *
 * <p>Only INR is accepted. A sum marked in another currency is rejected rather
 * than parsed, because treating USD 100 as Rs 100 is worse than ignoring it.
 */
public final class MoneyParser {

    private MoneyParser() {
    }

    /** More digits than this is not an amount, whatever else it may be. */
    private static final int MAX_RUPEE_DIGITS = 15;

    /**
     * Western grouping ({@code 1,000,000}), Indian grouping
     * ({@code 12,34,567}), or no grouping at all. Deliberately refuses
     * nonsense like {@code 1,2,3}.
     */
    /**
     * What an amount looks like, for parsers that must anchor on a label.
     * Shared so that "an amount" means one thing across the whole app.
     */
    @VisibleForTesting
    public static final String AMOUNT_REGEX =
            "(?:\\d{1,3}(?:,\\d{3})+|\\d{1,2}(?:,\\d{2})*,\\d{3}|\\d+)(?:\\.\\d{1,2})?";

    /** Currency markers this app accepts, for the same reason. */
    @VisibleForTesting
    public static final String CURRENCY_REGEX = "(?:INR|RS|₹)\\.?";

    private static final String GROUPED_DIGITS =
            "(?:\\d{1,3}(?:,\\d{3})+|\\d{1,2}(?:,\\d{2})*,\\d{3}|\\d+)";

    /** INR, Rs, Rs. or the rupee sign. Anything else is another currency. */
    private static final String CURRENCY = "(?:INR|RS|₹)\\.?";

    private static final Pattern STRICT = Pattern.compile(
            "^\\s*(?:" + CURRENCY + "\\s*)?(" + GROUPED_DIGITS + ")(?:\\.(\\d{1,2}))?\\s*$",
            Pattern.CASE_INSENSITIVE);

    /**
     * Inside a sentence the currency marker is required, so that a card's last
     * four digits or a date cannot be mistaken for a sum of money.
     */
    private static final Pattern IN_TEXT = Pattern.compile(
            // The lookbehind stops the "rs" inside a word such as "hrs" from
            // being read as a currency marker.
            "(?<![A-Za-z0-9])" + CURRENCY + "\\s*(" + GROUPED_DIGITS + ")(?:\\.(\\d{1,2}))?",
            Pattern.CASE_INSENSITIVE);

    /**
     * Parses a whole string that should be nothing but an amount.
     *
     * @return the amount in paise, or empty if this is not an INR amount.
     */
    @NonNull
    public static OptionalLong parsePaise(@Nullable String text) {
        if (text == null) {
            return OptionalLong.empty();
        }
        Matcher m = STRICT.matcher(text);
        return m.matches() ? toPaise(m.group(1), m.group(2)) : OptionalLong.empty();
    }

    /**
     * Finds the first INR amount inside a longer message.
     *
     * @return the amount in paise, or empty if the text names no rupee sum.
     */
    @NonNull
    public static OptionalLong findFirstPaise(@Nullable String body) {
        if (body == null) {
            return OptionalLong.empty();
        }
        Matcher m = IN_TEXT.matcher(body);
        while (m.find()) {
            OptionalLong paise = toPaise(m.group(1), m.group(2));
            if (paise.isPresent()) {
                return paise;
            }
        }
        return OptionalLong.empty();
    }

    @NonNull
    private static OptionalLong toPaise(@NonNull String rupees, @Nullable String decimals) {
        String digits = rupees.replace(",", "");
        if (digits.isEmpty() || digits.length() > MAX_RUPEE_DIGITS) {
            return OptionalLong.empty();
        }
        // "100.5" means fifty paise, not five.
        String paiseDigits = decimals == null ? "00" : (decimals + "0").substring(0, 2);
        try {
            return OptionalLong.of(
                    Math.addExact(Math.multiplyExact(Long.parseLong(digits), 100L),
                            Long.parseLong(paiseDigits)));
        } catch (ArithmeticException | NumberFormatException e) {
            return OptionalLong.empty();
        }
    }

    /**
     * Formats paise the way the rest of India writes money: {@code ₹12,34,567.89}.
     */
    @NonNull
    public static String format(long paise) {
        boolean negative = paise < 0;
        long absolute = Math.abs(paise);
        String rupees = groupIndian(Long.toString(absolute / 100L));
        long remainder = absolute % 100L;
        return (negative ? "-₹" : "₹") + rupees + "." + (remainder < 10 ? "0" : "") + remainder;
    }

    /** Last three digits in one group, then pairs: 1234567 becomes 12,34,567. */
    @NonNull
    private static String groupIndian(@NonNull String digits) {
        if (digits.length() <= 3) {
            return digits;
        }
        String head = digits.substring(0, digits.length() - 3);
        String tail = digits.substring(digits.length() - 3);
        StringBuilder grouped = new StringBuilder();
        int i = head.length();
        while (i > 2) {
            grouped.insert(0, "," + head.substring(i - 2, i));
            i -= 2;
        }
        grouped.insert(0, head.substring(0, i));
        return grouped + "," + tail;
    }
}
