package com.shivankar.organiseeverything.data.parse;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Axis card alerts (the Airtel Axis credit card).
 *
 * <p>Axis sends card and account messages from the same entity code, so the
 * split is made here, in the body, and not by the sender. This parser claims
 * only a body carrying an Axis card marker; {@link AxisAccountParser} refuses
 * one. Nothing is shared between them, which is the point: when Axis changes
 * one format the other is untouched.
 *
 * <p><strong>Provisional.</strong> No real Axis card <em>purchase</em> alert
 * has been seen yet. What is confirmed is how Axis writes the card itself —
 * "Axis Bank Card no.: XXNNNN" in an AutoPay alert and "Axis Bank card XXNNNN"
 * in an OTP — so the marker and the mask are taken from real messages and the
 * verb patterns cover how Axis words a spend elsewhere. The first genuine card
 * purchase lands in the review bucket if these are wrong, which is exactly
 * what the bucket is there to tell us.
 */
public class AxisCardParser implements BankParser {

    public static final String FAMILY = "AXIS_CARD";

    private static final int FLAGS = Pattern.CASE_INSENSITIVE;

    /** "Axis Bank Card no.: XX7310", "Card no. XX7310", "card XX7310". */
    private static final Pattern CARD_MARKER = Pattern.compile(
            "\\bcard\\s*(?:no\\.?)?\\s*:?\\s*([Xx]{2,4}\\d{3,4})", FLAGS);

    /**
     * An account message, even one that names a card.
     *
     * <p>The two Axis parsers have to exclude each other, and until this
     * existed only one side did. A debit from the account that settles a card
     * reads "debited from A/c no. ... to card XX...": the card marker here is
     * loose enough to match that "card XX...", this parser is tried first, and
     * so the bill payment was being booked as a card spend — with the card's
     * mask instead of the account's, which is also what transfer detection
     * needs to recognise a bill payment. The money left the account, so the
     * account parser owns the message.
     */
    private static final Pattern ACCOUNT_MARKER = Pattern.compile("\\bA/c\\s*no\\.?", FLAGS);

    /** "Spent Card no. XX7310 INR 1,499.00" */
    private static final Pattern VERB_THEN_AMOUNT = Pattern.compile(
            "\\b(spent|debited)\\b[^\\n]{0,60}?" + MoneyParser.CURRENCY_REGEX
                    + "\\s*(" + MoneyParser.AMOUNT_REGEX + ")", FLAGS);

    /** "INR 1,499.00 spent on Axis Bank Card no. XX7310" */
    private static final Pattern AMOUNT_THEN_VERB = Pattern.compile(
            MoneyParser.CURRENCY_REGEX + "\\s*(" + MoneyParser.AMOUNT_REGEX + ")"
                    + "\\s+(spent|debited)\\b", FLAGS);

    private static final Pattern MERCHANT = Pattern.compile(
            "\\bat\\s+(.+?)\\s+on\\s+\\d", FLAGS);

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

        if (ACCOUNT_MARKER.matcher(body).find()) {
            return Optional.empty();
        }

        Matcher card = CARD_MARKER.matcher(body);
        if (!card.find()) {
            return Optional.empty();
        }
        String mask = card.group(1).toUpperCase(Locale.ROOT);

        String amountToken = null;
        Matcher amountFirst = AMOUNT_THEN_VERB.matcher(body);
        if (amountFirst.find()) {
            amountToken = amountFirst.group(1);
        } else {
            Matcher verbFirst = VERB_THEN_AMOUNT.matcher(body);
            if (verbFirst.find()) {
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

        String counterparty = null;
        Matcher merchant = MERCHANT.matcher(body);
        if (merchant.find()) {
            String captured = merchant.group(1).trim();
            counterparty = captured.isEmpty() ? null : captured;
        }

        LocalDateTime bodyTimestamp = DateParser.findFirst(body).orElse(null);

        // A card spend is always a debit. "BLOCK DC" and the like describe how
        // to stop the card, not which way the money went.
        return Optional.of(new ParsedTransaction(
                FAMILY, paise.getAsLong(), Direction.DEBIT, mask, counterparty, null,
                bodyTimestamp));
    }
}
