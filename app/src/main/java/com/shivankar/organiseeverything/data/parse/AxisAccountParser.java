package com.shivankar.organiseeverything.data.parse;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Axis Bank account alerts: the debits and credits against the savings
 * account, not the card.
 *
 * <p>Axis sends account and card messages from the same entity code, so this
 * parser has to tell them apart itself. "A/c no." marks an account message and
 * "Card no." marks a card one; a body carrying the card marker is handed back
 * unparsed for the card parser to claim.
 *
 * <p>The amount is anchored on the bank's own verb and never on position. The
 * same message carries "Avl Bal INR ..." and reading the first amount in the
 * text would book the running balance as the expense.
 */
public class AxisAccountParser implements BankParser {

    public static final String FAMILY = "AXIS_ACCOUNT";

    private static final int FLAGS = Pattern.CASE_INSENSITIVE;

    private static final Pattern ACCOUNT_MARKER = Pattern.compile("\\bA/c\\s*no\\.?", FLAGS);
    private static final Pattern CARD_MARKER = Pattern.compile("\\bcard\\s*no\\.?", FLAGS);

    /** "INR 450.00 debited from ..." */
    private static final Pattern AMOUNT_THEN_VERB = Pattern.compile(
            MoneyParser.CURRENCY_REGEX + "\\s*(" + MoneyParser.AMOUNT_REGEX + ")"
                    + "\\s+(debited|credited)\\b", FLAGS);

    /** "... credited with INR 50,000.00" */
    private static final Pattern VERB_THEN_AMOUNT = Pattern.compile(
            "\\b(debited|credited)\\s+(?:with|by)\\s+"
                    + MoneyParser.CURRENCY_REGEX + "\\s*(" + MoneyParser.AMOUNT_REGEX + ")",
            FLAGS);

    private static final Pattern MASK = Pattern.compile(
            "\\bA/c\\s*no\\.?\\s*([Xx]{2,3}\\d{3,4})", FLAGS);

    /** UPI/P2A/&lt;ref&gt;/&lt;name&gt;, and the three-segment form without the mode. */
    private static final Pattern UPI_REFERENCE = Pattern.compile(
            "UPI/(?:[A-Za-z0-9]{2,4}/)?(\\d{6,})/([^.\\n]*)", FLAGS);

    @NonNull
    @Override
    public String family() {
        return FAMILY;
    }

    @NonNull
    @Override
    public Optional<ParsedTransaction> parse(@Nullable String body) {
        if (body == null || body.isEmpty()) {
            return Optional.empty();
        }
        if (!ACCOUNT_MARKER.matcher(body).find() || CARD_MARKER.matcher(body).find()) {
            return Optional.empty();
        }

        String amountToken = null;
        String verb = null;

        Matcher amountFirst = AMOUNT_THEN_VERB.matcher(body);
        if (amountFirst.find()) {
            amountToken = amountFirst.group(1);
            verb = amountFirst.group(2);
        } else {
            Matcher verbFirst = VERB_THEN_AMOUNT.matcher(body);
            if (verbFirst.find()) {
                verb = verbFirst.group(1);
                amountToken = verbFirst.group(2);
            }
        }
        if (amountToken == null) {
            return Optional.empty();
        }

        OptionalLong paise = MoneyParser.parsePaise(amountToken);
        if (!paise.isPresent()) {
            return Optional.empty();
        }

        Direction direction = verb.toLowerCase(java.util.Locale.ROOT).startsWith("credit")
                ? Direction.CREDIT
                : Direction.DEBIT;

        String mask = null;
        Matcher maskMatch = MASK.matcher(body);
        if (maskMatch.find()) {
            mask = maskMatch.group(1).toUpperCase(java.util.Locale.ROOT);
        }

        String reference = null;
        String counterparty = null;
        Matcher upi = UPI_REFERENCE.matcher(body);
        if (upi.find()) {
            reference = upi.group(1);
            counterparty = blankToNull(upi.group(2));
        }

        LocalDateTime bodyTimestamp = DateParser.findFirst(body).orElse(null);

        return Optional.of(new ParsedTransaction(
                FAMILY, paise.getAsLong(), direction, mask, counterparty, reference,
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
