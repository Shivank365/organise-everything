package com.shivankar.organiseeverything.data.parse;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ParserRegistryTest {

    private static final String AXIS_DEBIT =
            "INR 450.00 debited from A/c no. XX4903 on 06-12-26, 21:03:32 "
                    + "UPI/P2A/123456789012/EXAMPLE PAYEE. Avl Bal INR 12,500.00";

    private static final String AXIS_CARD_SPEND =
            "Spent Card no. XX7310 INR 1,499.00 03-12-26 18:40:11 EXAMPLE STORE "
                    + "Avl Lmt INR 1,20,000.00";

    private static final String CANARA_DEBIT =
            "Dear Customer, Acct XXX318 Dr. INR 2,640.00 on 05/11/26 to EXAMPLE PAYEE; "
                    + "UPI: 663014529877; Bal INR 2,13,905.44-CanaraBank";

    private static final String HDFC_SPEND =
            "Rs.187 spent on HDFC Bank Card x9034 at EXAMPLE MART on 2026-11-05:14:22:09";

    private static final String HSBC_SPEND =
            "HSBC: Rs 418.65 spent on your HSBC Credit Card ending 4417 at EXAMPLE DINER "
                    + "on 03 Dec 2026 through UPI: 551204338192.";

    private final ParserRegistry registry = ParserRegistry.withDefaults();

    @Test
    public void routesAnAxisMessageToTheAxisAccountParser() {
        assertEquals(AxisAccountParser.FAMILY,
                registry.parse("AXISBK", AXIS_DEBIT).get().family);
    }

    @Test
    public void theEntityCodeIsMatchedCaseInsensitively() {
        assertTrue(registry.parse("axisbk", AXIS_DEBIT).isPresent());
    }

    @Test
    public void aSenderWithNoParsersYieldsEmpty() {
        assertFalse(registry.parse("NEWBNK", AXIS_DEBIT).isPresent());
        assertFalse(registry.parse(null, AXIS_DEBIT).isPresent());
    }

    @Test
    public void oneAxisSenderIsSplitIntoTwoFamiliesByTheBody() {
        // The reason the router exists. Axis sends card and account alerts
        // from the same entity code, so the sender cannot decide this.
        assertEquals(AxisAccountParser.FAMILY,
                registry.parse("AXISBK", AXIS_DEBIT).get().family);
        assertEquals(AxisCardParser.FAMILY,
                registry.parse("AXISBK", AXIS_CARD_SPEND).get().family);
    }

    @Test
    public void everyBankRoutesToItsOwnFamily() {
        assertEquals(CanaraParser.FAMILY, registry.parse("CANBNK", CANARA_DEBIT).get().family);
        assertEquals(HdfcCardParser.FAMILY, registry.parse("HDFCBK", HDFC_SPEND).get().family);
        assertEquals(HsbcCardParser.FAMILY, registry.parse("HSBCIN", HSBC_SPEND).get().family);
    }

    @Test
    public void aBodyOfferedUnderTheWrongSenderIsNotParsed() {
        // Routing narrows by sender first, so a Canara body arriving under the
        // HSBC code finds no parser that recognises it rather than being
        // quietly booked by whichever parser was feeling generous.
        assertFalse(registry.parse("HSBCIN", CANARA_DEBIT).isPresent());
        assertFalse(registry.parse("CANBNK", HDFC_SPEND).isPresent());
    }

    @Test
    public void aKnownSenderWhoseBodyNoParserRecognisesYieldsEmpty() {
        // Empty means review, not failure.
        assertFalse(registry.parse("AXISBK", "Your statement is ready.").isPresent());
    }

    @Test
    public void takesTheFirstParserThatMatches() {
        BankParser never = new BankParser() {
            @androidx.annotation.NonNull
            @Override
            public String family() {
                return "NEVER";
            }

            @androidx.annotation.NonNull
            @Override
            public java.util.Optional<ParsedTransaction> parse(
                    @androidx.annotation.Nullable String body) {
                return java.util.Optional.empty();
            }
        };
        ParserRegistry ordered = new ParserRegistry()
                .register("AXISBK", never)
                .register("AXISBK", new AxisAccountParser());

        assertEquals(AxisAccountParser.FAMILY, ordered.parse("AXISBK", AXIS_DEBIT).get().family);
    }
}
