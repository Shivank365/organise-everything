package com.shivankar.organiseeverything.data.sms;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.shivankar.organiseeverything.data.parse.MoneyParser;

import java.util.regex.Pattern;

/**
 * Decides what happens to an SMS before any parser sees it.
 *
 * <p>The discard rules run first and they run unconditionally. An Axis card
 * OTP carries an amount, the card's masked digits, a merchant name and a
 * timestamp, and it arrives from the correct transactional sender:
 * structurally it is indistinguishable from a spend alert. Parsed, it books a
 * charge that has not happened, and books it a second time when the real alert
 * arrives. Kept for review, it writes an OTP to disk, which the privacy
 * constraints forbid outright. So it is discarded on sight.
 */
public class MessageFilter {

    private static final Pattern SIX_DIGIT_CODE_AT_START = Pattern.compile("^\\s*\\d{6}\\b");

    private static final Pattern OTP_LANGUAGE = Pattern.compile(
            "\\bOTP\\b"
                    + "|\\bone[- ]time[- ]password\\b"
                    + "|\\bdo not share\\b"
                    + "|\\bnever share\\b"
                    + "|\\bvalid for \\d+\\s*min",
            Pattern.CASE_INSENSITIVE);

    /** What the message is about. */
    private static final Pattern MANDATE_SUBJECT = Pattern.compile(
            "\\bauto[- ]?pay\\b|\\be?-?mandate\\b|\\bstanding instruction\\b",
            Pattern.CASE_INSENSITIVE);

    /**
     * What happened to it. Gated on the lifecycle words specifically: an
     * AutoPay <em>debit</em> alert is a real expense and must not be caught
     * here just because it says AutoPay.
     */
    private static final Pattern MANDATE_LIFECYCLE = Pattern.compile(
            "\\bactivat\\w*|\\bregist\\w*|\\bmodif\\w*|\\bcancel\\w*|\\bset[- ]?up\\b"
                    + "|\\bmax limit\\b",
            Pattern.CASE_INSENSITIVE);

    /** The words that make an unknown sender worth a human glance. */
    private static final Pattern TRANSACTION_LANGUAGE = Pattern.compile(
            "\\b(debited|credited|spent|withdrawn)\\b|\\b(dr|cr)\\.",
            Pattern.CASE_INSENSITIVE);

    @NonNull
    private final SenderLookup known;

    public MessageFilter(@NonNull SenderLookup known) {
        this.known = known;
    }

    @NonNull
    public FilterDecision decide(@Nullable String rawSender, @Nullable String rawBody) {
        NormalisedSender sender = SenderNormaliser.normalise(rawSender, known.knownCodes());
        String body = rawBody == null ? "" : rawBody;

        // --- Discard rules. These run before anything else. ---

        if (sender.isPromotional()) {
            // Decided on the suffix alone. Guessing from body keywords gets
            // this wrong in both directions.
            return decision(FilterOutcome.DISCARD, "promotional sender suffix -P", sender);
        }
        if (SIX_DIGIT_CODE_AT_START.matcher(body).find()) {
            return decision(FilterOutcome.DISCARD, "six-digit code at start of body", sender);
        }
        if (OTP_LANGUAGE.matcher(body).find()) {
            return decision(FilterOutcome.DISCARD, "one-time password", sender);
        }

        // --- Mandates. No money has moved, so there is nothing to book. ---

        if (MANDATE_SUBJECT.matcher(body).find() && MANDATE_LIFECYCLE.matcher(body).find()) {
            return decision(FilterOutcome.REVIEW,
                    "mandate activation or change, no money moved", sender);
        }

        // --- Known senders go on to the parsers. ---

        if (known.isKnown(sender.entityCode)) {
            // Once the parser registry exists, a known sender whose message no
            // parser matches falls through to REVIEW rather than being lost.
            return decision(FilterOutcome.ACCEPT, "known sender " + sender.entityCode, sender);
        }

        // --- The unknown-sender net. ---

        boolean namesAnAmount = MoneyParser.findFirstPaise(body).isPresent();
        boolean talksAboutMoneyMoving = TRANSACTION_LANGUAGE.matcher(body).find();
        if (namesAnAmount && talksAboutMoneyMoving) {
            // Never counted and never trusted, but it appears in a list that
            // gets looked at, so a new route or entity code announces itself
            // instead of silently losing transactions.
            return decision(FilterOutcome.REVIEW, "unknown sender", sender);
        }

        return decision(FilterOutcome.DISCARD, "not a transactional message", sender);
    }

    @NonNull
    private static FilterDecision decision(@NonNull FilterOutcome outcome,
                                           @NonNull String reason,
                                           @NonNull NormalisedSender sender) {
        return new FilterDecision(outcome, reason, sender);
    }
}
