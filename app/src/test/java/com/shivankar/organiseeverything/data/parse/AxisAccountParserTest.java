package com.shivankar.organiseeverything.data.parse;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDateTime;
import java.util.Optional;

/**
 * Fixtures keep the shape of a real Axis alert and invent every value: the
 * amounts, the masked account, the UPI reference and the counterparty are all
 * made up.
 */
public class AxisAccountParserTest {

    private final AxisAccountParser parser = new AxisAccountParser();

    private ParsedTransaction parse(String body) {
        Optional<ParsedTransaction> parsed = parser.parse(body);
        assertTrue("expected this body to parse", parsed.isPresent());
        return parsed.get();
    }

    @Test
    public void parsesAUpiDebit() {
        ParsedTransaction t = parse("INR 450.00 debited from A/c no. XX4903 on "
                + "06-12-26, 21:03:32 UPI/P2A/123456789012/EXAMPLE PAYEE. "
                + "Avl Bal INR 12,500.00. If not you, SMS BLOCKUPI to 1800000000");

        assertEquals(AxisAccountParser.FAMILY, t.family);
        assertEquals(45000L, t.amountPaise);
        assertEquals(Direction.DEBIT, t.direction);
        assertEquals("XX4903", t.accountMask);
        assertEquals("123456789012", t.reference);
        assertEquals("EXAMPLE PAYEE", t.counterparty);
        assertEquals(LocalDateTime.of(2026, 12, 6, 21, 3, 32), t.bodyTimestamp);
    }

    @Test
    public void takesTheTransactionAmountAndNotTheRunningBalance() {
        // The single most important assertion in this class. Reading the
        // first amount in the text would book the balance as the expense.
        ParsedTransaction t = parse("INR 450.00 debited from A/c no. XX4903 on 06-12-26. "
                + "Avl Bal INR 12,500.00");

        assertEquals(45000L, t.amountPaise);
    }

    @Test
    public void takesTheAmountEvenWhenTheBalanceIsWrittenFirst() {
        ParsedTransaction t = parse("A/c no. XX4903. Avl Bal INR 12,500.00. "
                + "INR 450.00 debited on 06-12-26");

        assertEquals(45000L, t.amountPaise);
    }

    @Test
    public void parsesACreditWrittenAsCreditedWith() {
        ParsedTransaction t = parse("A/c no. XX4903 credited with INR 50,000.00 on "
                + "06-12-26. Avl Bal INR 62,500.00");

        assertEquals(5000000L, t.amountPaise);
        assertEquals(Direction.CREDIT, t.direction);
        assertEquals("XX4903", t.accountMask);
    }

    @Test
    public void handlesLakhGroupingInTheAmount() {
        ParsedTransaction t = parse("A/c no. XX4903 credited with INR 1,07,516.18 on 06-12-26");

        assertEquals(10751618L, t.amountPaise);
    }

    @Test
    public void handlesAUpiReferenceWithoutAModeSegment() {
        ParsedTransaction t = parse("INR 100.00 debited from A/c no. XX4903 on 06-12-26 "
                + "UPI/987654321098/ANOTHER PAYEE.");

        assertEquals("987654321098", t.reference);
        assertEquals("ANOTHER PAYEE", t.counterparty);
    }

    @Test
    public void aMessageWithNoUpiSegmentStillParses() {
        ParsedTransaction t = parse("INR 2,000.00 debited from A/c no. XX4903 on 06-12-26 "
                + "by ATM WDL. Avl Bal INR 10,000.00");

        assertEquals(200000L, t.amountPaise);
        assertNull(t.reference);
        assertNull(t.counterparty);
    }

    // ---------- messages this parser must leave alone ----------

    @Test
    public void refusesAnAxisCardMessage() {
        // Same sender, different family. The card parser will claim this one.
        Optional<ParsedTransaction> parsed = parser.parse(
                "Txn amt: INR 1,499.00 on Axis Bank Card no. XX7310 at EXAMPLE STORE "
                        + "on 06-12-26 21:03:32");

        assertFalse(parsed.isPresent());
    }

    @Test
    public void refusesAMessageWithNoAccountMarker() {
        assertFalse(parser.parse("INR 450.00 debited on 06-12-26").isPresent());
    }

    @Test
    public void refusesAMessageWithNoAmountNextToAVerb() {
        assertFalse(parser.parse("A/c no. XX4903 statement is ready. Avl Bal INR 12,500.00")
                .isPresent());
    }

    @Test
    public void refusesNullAndEmpty() {
        assertFalse(parser.parse(null).isPresent());
        assertFalse(parser.parse("").isPresent());
    }

    @Test
    public void claimsAnAccountDebitThatNamesACard() {
        String body = "INR 8,000.00 debited from A/c no. XX4903 on 05-11-26, 11:30:00 "
                + "UPI/P2A/999888777666/Payment to card XX7310. Avl Bal INR 4,500.00";

        ParsedTransaction parsed = new AxisAccountParser().parse(body).orElseThrow(
                () -> new AssertionError("a bill payment leaves the account"));

        assertEquals(800_000L, parsed.amountPaise);
        assertEquals("the account it left, not the card it paid", "XX4903", parsed.accountMask);
        assertEquals(Direction.DEBIT, parsed.direction);
    }
}
