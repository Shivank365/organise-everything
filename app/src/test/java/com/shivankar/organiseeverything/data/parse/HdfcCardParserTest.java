package com.shivankar.organiseeverything.data.parse;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDateTime;
import java.util.Optional;

/**
 * Fixtures keep the shape of a real HDFC card alert and invent every value:
 * the amount, the card digits, the merchant and both helplines are made up.
 */
public class HdfcCardParserTest {

    private final HdfcCardParser parser = new HdfcCardParser();

    private static final String SPEND =
            "Rs.187 spent on HDFC Bank Card x9034 at EXAMPLE MART "
                    + "on 2026-11-05:14:22:09.Not U? Call 18000000000"
                    + "/SMS BLOCK DC 9034 to 7300000000";

    private ParsedTransaction parse(String body) {
        Optional<ParsedTransaction> parsed = parser.parse(body);
        assertTrue("expected this body to parse", parsed.isPresent());
        return parsed.get();
    }

    @Test
    public void parsesACardSpend() {
        ParsedTransaction t = parse(SPEND);

        assertEquals(HdfcCardParser.FAMILY, t.family);
        assertEquals(18700L, t.amountPaise);
        assertEquals(Direction.DEBIT, t.direction);
        assertEquals("x9034", t.accountMask);
        assertEquals("EXAMPLE MART", t.counterparty);
        assertNull("this format carries no UPI reference", t.reference);
    }

    @Test
    public void readsTheRunTogetherTimestamp() {
        // 2026-11-05:14:22:09 — a colon where every other bank puts a space.
        assertEquals(LocalDateTime.of(2026, 11, 5, 14, 22, 9), parse(SPEND).bodyTimestamp);
    }

    @Test
    public void readsAnAmountWrittenTightAgainstTheCurrency() {
        // "Rs.187", not "Rs 187.00". No decimal part at all.
        assertEquals(18700L, parse(SPEND).amountPaise);
    }

    @Test
    public void handlesAMerchantNameWithSpaces() {
        ParsedTransaction t = parse(
                "Rs.1,249.50 spent on HDFC Bank Card x9034 at EXAMPLE GENERAL STORE "
                        + "on 2026-11-05:14:22:09.Not U? Call 18000000000");

        assertEquals("EXAMPLE GENERAL STORE", t.counterparty);
        assertEquals(124950L, t.amountPaise);
    }

    @Test
    public void theBlockDcSuffixDoesNotDecideTheDirection() {
        // "BLOCK DC" says how to stop the card, not which way money went. The
        // verb does, and the verb is "spent".
        assertEquals(Direction.DEBIT, parse(SPEND).direction);
    }

    @Test
    public void refusesAMessageFromAnotherBank() {
        assertFalse(parser.parse(
                "HSBC: Rs 418.65 spent on your HSBC Credit Card ending 4417 "
                        + "at EXAMPLE DINER on 03 Dec 2026").isPresent());
    }

    @Test
    public void refusesAnHdfcMessageThatIsNotACardSpend() {
        assertFalse(parser.parse(
                "Your HDFC Bank Card x9034 bill of Rs.4,820.00 is due on 2026-11-28").isPresent());
    }

    @Test
    public void refusesEmptyAndNullBodies() {
        assertFalse(parser.parse(null).isPresent());
        assertFalse(parser.parse("").isPresent());
    }
}
