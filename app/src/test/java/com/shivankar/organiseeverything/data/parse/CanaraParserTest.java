package com.shivankar.organiseeverything.data.parse;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDateTime;
import java.util.Optional;

/**
 * Fixtures keep the shape of real Canara alerts and invent every value: the
 * amounts, the account digits, the counterparty names, the UPI references,
 * the balances and the helpline are all made up.
 */
public class CanaraParserTest {

    private final CanaraParser parser = new CanaraParser();

    private static final String DEBIT =
            "Dear Customer, Acct XXX318 Dr. INR 2,640.00 on 05/11/26 to EXAMPLE PAYEE; "
                    + "UPI: 663014529877; Bal INR 2,13,905.44."
                    + "Not you?SMS BLOCKUPI to 9900000000-CanaraBank";

    private static final String CREDIT =
            "Dear Customer, Acct XXX318 credited with INR 75,000.00 on 01/11/26 "
                    + "from EXAMPLE SENDER; UPI:441209887766; Bal INR 2,88,905.44-CanaraBank";

    private ParsedTransaction parse(String body) {
        Optional<ParsedTransaction> parsed = parser.parse(body);
        assertTrue("expected this body to parse", parsed.isPresent());
        return parsed.get();
    }

    @Test
    public void parsesADebitWrittenAsDr() {
        ParsedTransaction t = parse(DEBIT);

        assertEquals(CanaraParser.FAMILY, t.family);
        assertEquals(264000L, t.amountPaise);
        assertEquals(Direction.DEBIT, t.direction);
        assertEquals("XXX318", t.accountMask);
        assertEquals("EXAMPLE PAYEE", t.counterparty);
        assertEquals("663014529877", t.reference);
        assertEquals(LocalDateTime.of(2026, 11, 5, 0, 0), t.bodyTimestamp);
    }

    @Test
    public void parsesACreditSpeltOut() {
        ParsedTransaction t = parse(CREDIT);

        assertEquals(7500000L, t.amountPaise);
        assertEquals(Direction.CREDIT, t.direction);
        assertEquals("XXX318", t.accountMask);
        assertEquals("EXAMPLE SENDER", t.counterparty);
        assertEquals("441209887766", t.reference);
    }

    @Test
    public void takesTheTransactionAmountAndNotTheBalance() {
        // Every one of these messages carries "Bal INR ..." in lakh grouping.
        // Anchoring on the verb is the only thing keeping it out of the total.
        assertEquals(264000L, parse(DEBIT).amountPaise);
        assertEquals(7500000L, parse(CREDIT).amountPaise);
    }

    @Test
    public void doesNotMistakeTheHelplineForThePayee() {
        // The debit ends "SMS BLOCKUPI to 9900000000-CanaraBank". A looser
        // rule than "up to the next semicolon" files the bank as the payee.
        assertEquals("EXAMPLE PAYEE", parse(DEBIT).counterparty);
    }

    @Test
    public void readsTheUpiReferenceWithOrWithoutASpace() {
        // "UPI: 6630..." on the debit, "UPI:4412..." on the credit.
        assertEquals("663014529877", parse(DEBIT).reference);
        assertEquals("441209887766", parse(CREDIT).reference);
    }

    @Test
    public void readsADayFirstSlashDate() {
        assertEquals(LocalDateTime.of(2026, 11, 1, 0, 0), parse(CREDIT).bodyTimestamp);
    }

    @Test
    public void parsesACreditWrittenAsCr() {
        ParsedTransaction t = parse(
                "Dear Customer, Acct XXX318 Cr. INR 1,500.00 on 05/11/26 "
                        + "from EXAMPLE SENDER; UPI: 441209887766; Bal INR 2,15,405.44-CanaraBank");

        assertEquals(150000L, t.amountPaise);
        assertEquals(Direction.CREDIT, t.direction);
    }

    @Test
    public void refusesAMessageWithNoAccountMarker() {
        assertFalse(parser.parse(
                "Dear Customer, Dr. INR 2,640.00 on 05/11/26 to EXAMPLE PAYEE-CanaraBank")
                .isPresent());
    }

    @Test
    public void refusesAnAccountMessageWithNoVerb() {
        assertFalse(parser.parse(
                "Dear Customer, Acct XXX318 Bal INR 2,13,905.44 as on 05/11/26-CanaraBank")
                .isPresent());
    }

    @Test
    public void refusesAMessageFromAnotherBank() {
        assertFalse(parser.parse(
                "INR 450.00 debited from A/c no. XX4903 on 06-12-26").isPresent());
    }

    @Test
    public void refusesEmptyAndNullBodies() {
        assertFalse(parser.parse(null).isPresent());
        assertFalse(parser.parse("").isPresent());
    }
}
