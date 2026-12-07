package com.shivankar.organiseeverything.data.parse;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ParserRegistryTest {

    private static final String AXIS_DEBIT =
            "INR 450.00 debited from A/c no. XX4903 on 06-12-26, 21:03:32 "
                    + "UPI/P2A/123456789012/EXAMPLE PAYEE. Avl Bal INR 12,500.00";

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
        assertFalse(registry.parse("CANBNK", AXIS_DEBIT).isPresent());
        assertFalse(registry.parse(null, AXIS_DEBIT).isPresent());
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
