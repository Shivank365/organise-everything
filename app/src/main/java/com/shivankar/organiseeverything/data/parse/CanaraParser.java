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
 * Canara Bank account alerts.
 *
 * <p>Two shapes, and they are not mirror images of each other:
 *
 * <pre>
 * Dear Customer, Acct XXXNNN Dr. INR N,NNN.NN on DD/MM/YY to NAME;
 *     UPI: NNNNNNNNNNNN; Bal INR N,NN,NNN.NN...-CanaraBank
 * Dear Customer, Acct XXXNNN credited with INR NN,NNN.NN on DD/MM/YY from NAME;
 *     UPI:NNNNNNNNNNNN; Bal INR N,NN,NNN.NN-CanaraBank
 * </pre>
 *
 * <p>A debit is written "Dr." and a credit is spelt out. The counterparty is
 * whatever sits between "to"/"from" and the next semicolon, which is also why
 * the pattern insists on that semicolon: the message ends with "SMS BLOCKUPI
 * to 99NNNNNNNN" and a looser rule would file the bank's own helpline as the
 * payee.
 *
 * <p>The amount is anchored on the verb. Reading the first amount in the text
 * would be right here by luck and wrong the moment Canara reorders a clause,
 * and "Bal INR ..." sits in every one of these messages waiting to be booked
 * as an expense.
 */
public class CanaraParser implements BankParser {

    public static final String FAMILY = "CANARA";

    private static final int FLAGS = Pattern.CASE_INSENSITIVE;

    private static final Pattern MASK = Pattern.compile(
            "\\bAcct\\.?\\s*([Xx]{2,4}\\d{3,6})", FLAGS);

    /** "Dr. INR 2,640.00", and the spelt-out form. */
    private static final Pattern DEBIT = Pattern.compile(
            "\\b(?:Dr\\.|debited\\s+(?:with|by))\\s*"
                    + MoneyParser.CURRENCY_REGEX + "\\s*(" + MoneyParser.AMOUNT_REGEX + ")",
            FLAGS);

    /** "credited with INR 50,000.00", and the abbreviated form. */
    private static final Pattern CREDIT = Pattern.compile(
            "\\b(?:Cr\\.|credited\\s+(?:with|by))\\s*"
                    + MoneyParser.CURRENCY_REGEX + "\\s*(" + MoneyParser.AMOUNT_REGEX + ")",
            FLAGS);

    private static final Pattern PAYEE = Pattern.compile("\\bto\\s+([^;]+?)\\s*;", FLAGS);
    private static final Pattern PAYER = Pattern.compile("\\bfrom\\s+([^;]+?)\\s*;", FLAGS);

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
        if (body == null || body.isEmpty()) {
            return Optional.empty();
        }

        Matcher maskMatch = MASK.matcher(body);
        if (!maskMatch.find()) {
            // Without the account marker this is not a Canara transaction
            // alert, whatever else the message happens to contain.
            return Optional.empty();
        }
        String mask = maskMatch.group(1).toUpperCase(Locale.ROOT);

        Direction direction;
        String amountToken;

        Matcher debit = DEBIT.matcher(body);
        Matcher credit = CREDIT.matcher(body);
        if (debit.find()) {
            direction = Direction.DEBIT;
            amountToken = debit.group(1);
        } else if (credit.find()) {
            direction = Direction.CREDIT;
            amountToken = credit.group(1);
        } else {
            return Optional.empty();
        }

        OptionalLong paise = MoneyParser.parsePaise(amountToken);
        if (!paise.isPresent()) {
            return Optional.empty();
        }

        String counterparty = null;
        Matcher party = direction == Direction.DEBIT
                ? PAYEE.matcher(body)
                : PAYER.matcher(body);
        if (party.find()) {
            String captured = party.group(1).trim();
            counterparty = captured.isEmpty() ? null : captured;
        }

        String reference = null;
        Matcher ref = REFERENCE.matcher(body);
        if (ref.find()) {
            reference = ref.group(1);
        }

        LocalDateTime bodyTimestamp = DateParser.findFirst(body).orElse(null);

        return Optional.of(new ParsedTransaction(
                FAMILY, paise.getAsLong(), direction, mask, counterparty, reference,
                bodyTimestamp));
    }
}
