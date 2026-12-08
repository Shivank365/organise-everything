package com.shivankar.organiseeverything.data.parse;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDateTime;
import java.util.Optional;

/**
 * Fixtures keep the shape of real Axis card alerts and invent every value.
 *
 * <p>The card marker and the mask come from messages that have actually been
 * seen — an AutoPay alert and an OTP. The purchase wording has not, so the two
 * orderings below are the parser's stated expectation rather than a
 * transcription, and the review bucket is what will correct them.
 */
public class AxisCardParserTest {

    private final AxisCardParser parser = new AxisCardParser();

    private ParsedTransaction parse(String body) {
        Optional<ParsedTransaction> parsed = parser.parse(body);
        assertTrue("expected this body to parse", parsed.isPresent());
        return parsed.get();
    }

    @Test
    public void parsesASpendWrittenVerbFirst() {
        ParsedTransaction t = parse(
                "Spent Card no. XX7310 INR 1,499.00 03-12-26 18:40:11 EXAMPLE STORE "
                        + "Avl Lmt INR 1,20,000.00");

        assertEquals(AxisCardParser.FAMILY, t.family);
        assertEquals(149900L, t.amountPaise);
        assertEquals(Direction.DEBIT, t.direction);
        assertEquals("XX7310", t.accountMask);
        assertEquals(LocalDateTime.of(2026, 12, 3, 18, 40, 11), t.bodyTimestamp);
    }

    @Test
    public void parsesASpendWrittenAmountFirst() {
        ParsedTransaction t = parse(
                "INR 1,499.00 spent on Axis Bank Card no. XX7310 at EXAMPLE STORE "
                        + "on 03-12-26 18:40:11");

        assertEquals(149900L, t.amountPaise);
        assertEquals("XX7310", t.accountMask);
        assertEquals("EXAMPLE STORE", t.counterparty);
    }

    @Test
    public void takesTheSpendAndNotTheAvailableLimit() {
        // The same trap as the account parser's running balance: the limit is
        // the larger number and sits in the same message.
        assertEquals(149900L, parse(
                "Spent Card no. XX7310 INR 1,499.00 03-12-26 18:40:11 EXAMPLE STORE "
                        + "Avl Lmt INR 1,20,000.00").amountPaise);
    }

    @Test
    public void readsTheMaskFromTheWordingAxisUsesInAutoPayAlerts() {
        // "Axis Bank Card no.: XX7310" — a colon after "no." that the spend
        // wording does not use. Both come from real messages.
        ParsedTransaction t = parse(
                "INR 1,499.00 debited on Axis Bank Card no.: XX7310 on 03-12-26");

        assertEquals("XX7310", t.accountMask);
    }

    @Test
    public void refusesAnAxisAccountMessage() {
        // The whole point of the split: one entity code, two formats.
        assertFalse(parser.parse(
                "INR 450.00 debited from A/c no. XX4903 on 06-12-26, 21:03:32 "
                        + "UPI/P2A/123456789012/EXAMPLE PAYEE").isPresent());
    }

    @Test
    public void refusesACardMessageWithNoAmount() {
        assertFalse(parser.parse(
                "Your Axis Bank Card no. XX7310 has been activated").isPresent());
    }

    @Test
    public void refusesEmptyAndNullBodies() {
        assertFalse(parser.parse(null).isPresent());
        assertFalse(parser.parse("").isPresent());
    }

    @Test
    public void refusesAnAccountDebitThatNamesACard() {
        // A bill payment: the money left the account, so this is the account
        // parser's message even though a card mask appears in it. Claiming it
        // here booked the card's mask instead of the account's, and a bill
        // payment cannot be recognised without the account it was paid from.
        String body = "INR 8,000.00 debited from A/c no. XX4903 on 05-11-26, 11:30:00 "
                + "UPI/P2A/999888777666/Payment to card XX7310. Avl Bal INR 4,500.00";

        assertFalse(new AxisCardParser().parse(body).isPresent());
    }

    @Test
    public void stillClaimsAnOrdinaryCardSpend() {
        String body = "INR 1,499.00 spent on Axis Bank Card no. XX7310 at EXAMPLE STORE "
                + "on 03-12-26. Not you? SMS BLOCK 7310";

        assertTrue(new AxisCardParser().parse(body).isPresent());
    }
}
