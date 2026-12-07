package com.shivankar.organiseeverything.data.parse;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * HDFC card alerts (the Swiggy HDFC Orange card).
 *
 * <p>Shape: "Rs.NNN spent on HDFC Bank Card xNNNN at MERCHANT on
 * YYYY-MM-DD:HH:mm:ss.Not U? Call ... /SMS BLOCK DC NNNN to ...".
 *
 * <p>Two traps in one message. The currency marker is written tight against
 * the amount as "Rs.233", and the timestamp runs the date into the time with a
 * colon where every other bank uses a space. The second one is why
 * {@link DateParser} carries a formatter of its own for this shape.
 *
 * <p>The trailing "BLOCK DC" is not a clue about the card type and nothing
 * here reads it. Direction comes from the bank's verb, and the verb is
 * "spent".
 */
public class HdfcCardParser implements BankParser {

    public static final String FAMILY = "HDFC_CARD";

    private static final int FLAGS = Pattern.CASE_INSENSITIVE;

    /** "Rs.233 spent on HDFC Bank Card x9034" */
    private static final Pattern SPEND = Pattern.compile(
            MoneyParser.CURRENCY_REGEX + "\\s*(" + MoneyParser.AMOUNT_REGEX + ")"
                    + "\\s+spent\\s+on\\s+HDFC\\s+Bank\\s+Card\\s+([Xx]?\\d{4})", FLAGS);

    /** "at EXAMPLE MART on 2026-11-20:17:16:13" */
    private static final Pattern MERCHANT = Pattern.compile(
            "\\bat\\s+(.+?)\\s+on\\s+\\d{4}-\\d{2}-\\d{2}", FLAGS);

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

        Matcher spend = SPEND.matcher(body);
        if (!spend.find()) {
            return Optional.empty();
        }

        OptionalLong paise = MoneyParser.parsePaise(spend.group(1));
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

        // No UPI reference in this format, so the dedupe key falls back to the
        // normalised body and the minute it arrived.
        return Optional.of(new ParsedTransaction(
                FAMILY, paise.getAsLong(), Direction.DEBIT, spend.group(2), counterparty, null,
                bodyTimestamp));
    }
}
