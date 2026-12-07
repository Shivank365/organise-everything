package com.shivankar.organiseeverything.data.parse;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * HSBC Rupay credit card alerts.
 *
 * <p>Shape: "HSBC: Rs ... spent on your HSBC Credit Card ending NNNN at
 * MERCHANT on DD Mon YYYY through UPI: NNNNNNNN." HSBC writes the card as four
 * bare digits after the word "ending", with no mask characters at all, and the
 * mask is kept as the bank wrote it rather than normalised into a house style
 * that would no longer match the message it came from.
 *
 * <p>Only spends are claimed. A refund or a statement alert is handed back
 * unparsed and lands in the review bucket, which is the honest outcome for a
 * shape nobody has shown this parser yet.
 */
public class HsbcCardParser implements BankParser {

    public static final String FAMILY = "HSBC_CARD";

    private static final int FLAGS = Pattern.CASE_INSENSITIVE;

    private static final Pattern MARKER = Pattern.compile("\\bHSBC\\b", FLAGS);

    /** "Rs 418.65 spent on your HSBC Credit Card ending 4417" */
    private static final Pattern SPEND = Pattern.compile(
            MoneyParser.CURRENCY_REGEX + "\\s*(" + MoneyParser.AMOUNT_REGEX + ")"
                    + "\\s+spent\\s+on\\s+your\\s+HSBC\\b[^\\d]{0,40}?"
                    + "ending\\s+(\\d{4})", FLAGS);

    /** "at EXAMPLE DINER on 06 Dec 2026" — anchored on the date, so a merchant may contain spaces. */
    private static final Pattern MERCHANT = Pattern.compile(
            "\\bat\\s+(.+?)\\s+on\\s+\\d{1,2}\\s+[A-Za-z]{3,9}\\s+\\d{4}", FLAGS);

    /** "through UPI: 551204338192" */
    private static final Pattern REFERENCE = Pattern.compile(
            "\\bUPI\\s*:?\\s*(\\d{6,})", FLAGS);

    @NonNull
    @Override
    public String family() {
        return FAMILY;
    }

    @NonNull
    @Override
    public Optional<ParsedTransaction> parse(@Nullable String body) {
        if (body == null || body.isEmpty() || !MARKER.matcher(body).find()) {
            return Optional.empty();
        }

        Matcher spend = SPEND.matcher(body);
        if (!spend.find()) {
            return Optional.empty();
        }

        OptionalLong paise = MoneyParser.parsePaise(spend.group(1));
        if (!paise.isPresent()) {
            return Optional.empty();
        }

        String mask = spend.group(2);

        String counterparty = null;
        Matcher merchant = MERCHANT.matcher(body);
        if (merchant.find()) {
            counterparty = blankToNull(merchant.group(1));
        }

        String reference = null;
        Matcher ref = REFERENCE.matcher(body);
        if (ref.find()) {
            reference = ref.group(1);
        }

        LocalDateTime bodyTimestamp = DateParser.findFirst(body).orElse(null);

        return Optional.of(new ParsedTransaction(
                FAMILY, paise.getAsLong(), Direction.DEBIT, mask, counterparty, reference,
                bodyTimestamp));
    }

    @Nullable
    private static String blankToNull(@Nullable String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
