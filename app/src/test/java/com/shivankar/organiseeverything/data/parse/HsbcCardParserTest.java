package com.shivankar.organiseeverything.data.parse;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDateTime;
import java.util.Optional;

/**
 * Fixtures keep the shape of a real HSBC Rupay alert and invent every value:
 * the amount, the card digits, the merchant, the UPI reference and the
 * helpline are all made up.
 */
public class HsbcCardParserTest {

    private final HsbcCardParser parser = new HsbcCardParser();

    private static final String SPEND =
            "HSBC: Rs 418.65 spent on your HSBC Credit Card ending 4417 at EXAMPLE DINER "
                    + "on 03 Dec 2026 through UPI: 551204338192. "
                    + "Trxn. not done by you? Call 18000000000.";

    private ParsedTransaction parse(String body) {
        Optional<ParsedTransaction> parsed = parser.parse(body);
        assertTrue("expected this body to parse", parsed.isPresent());
        return parsed.get();
    }

    @Test
    public void parsesACardSpend() {
        ParsedTransaction t = parse(SPEND);

        assertEquals(HsbcCardParser.FAMILY, t.family);
        assertEquals(41865L, t.amountPaise);
        assertEquals(Direction.DEBIT, t.direction);
        assertEquals("4417", t.accountMask);
        assertEquals("EXAMPLE DINER", t.counterparty);
        assertEquals("551204338192", t.reference);
        assertEquals(LocalDateTime.of(2026, 12, 3, 0, 0), t.bodyTimestamp);
    }

    @Test
    public void keepsTheCardDigitsAsHsbcWritesThem() {
        // HSBC writes four bare digits after "ending", with no mask characters
        // at all. Normalising them into XX4417 would stop matching the message.
        assertEquals("4417", parse(SPEND).accountMask);
    }

    @Test
    public void handlesAMerchantNameWithSpaces() {
        ParsedTransaction t = parse(
                "HSBC: Rs 1,204.00 spent on your HSBC Credit Card ending 4417 "
                        + "at EXAMPLE COFFEE HOUSE on 03 Dec 2026 through UPI: 551204338192.");

        assertEquals("EXAMPLE COFFEE HOUSE", t.counterparty);
        assertEquals(120400L, t.amountPaise);
    }

    @Test
    public void parsesASpendWithNoUpiReference() {
        ParsedTransaction t = parse(
                "HSBC: Rs 99.00 spent on your HSBC Credit Card ending 4417 "
                        + "at EXAMPLE DINER on 03 Dec 2026.");

        assertEquals(9900L, t.amountPaise);
        assertNull(t.reference);
    }

    @Test
    public void readsADebitCardWordingTheSameWay() {
        ParsedTransaction t = parse(
                "HSBC: Rs 250.00 spent on your HSBC Debit Card ending 4417 "
                        + "at EXAMPLE DINER on 03 Dec 2026 through UPI: 551204338192.");

        assertEquals(25000L, t.amountPaise);
        assertEquals("4417", t.accountMask);
    }

    @Test
    public void refusesAMessageFromAnotherBank() {
        assertFalse(parser.parse(
                "Rs.187 spent on HDFC Bank Card x9034 at EXAMPLE MART "
                        + "on 2026-11-05:14:22:09").isPresent());
    }

    @Test
    public void refusesAnHsbcMessageThatIsNotASpend() {
        // A statement reminder names an amount and a card and is not an
        // expense. Unparsed means review, which is the honest outcome.
        assertFalse(parser.parse(
                "HSBC: Your HSBC Credit Card ending 4417 statement for Rs 12,480.00 "
                        + "is ready. Due on 20 Dec 2026.").isPresent());
    }

    @Test
    public void refusesEmptyAndNullBodies() {
        assertFalse(parser.parse(null).isPresent());
        assertFalse(parser.parse("").isPresent());
    }
}
