package com.shivankar.organiseeverything.data.parse;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.OptionalLong;

/**
 * Fixtures keep the shape of real bank messages and invent every value.
 * No real amount, card number or account number appears in this repository.
 */
public class MoneyParserTest {

    private static long paise(String text) {
        OptionalLong parsed = MoneyParser.parsePaise(text);
        assertTrue("expected " + text + " to parse", parsed.isPresent());
        return parsed.getAsLong();
    }

    private static void rejected(String text) {
        assertFalse("expected " + text + " to be rejected",
                MoneyParser.parsePaise(text).isPresent());
    }

    // ---------- accepted forms ----------

    @Test
    public void parsesInrWithTwoDecimals() {
        assertEquals(149900L, paise("INR 1,499.00"));
    }

    @Test
    public void parsesRupeeWordForms() {
        assertEquals(123456L, paise("Rs 1,234.56"));
        assertEquals(123400L, paise("Rs.1234"));
        assertEquals(123400L, paise("RS 1234"));
        assertEquals(149900L, paise("INR1499"));
    }

    @Test
    public void parsesTheRupeeSign() {
        assertEquals(10000000L, paise("₹1,00,000.00"));
        assertEquals(50000L, paise("₹500"));
    }

    @Test
    public void parsesWithoutAnyCurrencyMarker() {
        assertEquals(149900L, paise("1,499.00"));
    }

    @Test
    public void handlesIndianLakhGrouping() {
        assertEquals(123456789L, paise("12,34,567.89"));
        assertEquals(10000000L, paise("1,00,000"));
    }

    @Test
    public void handlesWesternThousandsGrouping() {
        assertEquals(100000000L, paise("1,000,000"));
        assertEquals(100000L, paise("1,000"));
    }

    @Test
    public void aSingleDecimalDigitMeansTensOfPaise() {
        assertEquals(10050L, paise("INR 100.5"));
        assertEquals(10005L, paise("INR 100.05"));
    }

    @Test
    public void toleratesCaseAndSurroundingSpace() {
        assertEquals(149900L, paise("  inr 1,499.00 "));
        assertEquals(149900L, paise("rs. 1499"));
    }

    // ---------- rejected forms ----------

    @Test
    public void rejectsOtherCurrencies() {
        rejected("USD 100");
        rejected("$100");
        rejected("EUR 100.00");
    }

    @Test
    public void rejectsNonsense() {
        rejected(null);
        rejected("");
        rejected("   ");
        rejected("abc");
        rejected("INR");
        rejected("INR .");
    }

    @Test
    public void rejectsMoreThanTwoDecimalPlaces() {
        rejected("100.123");
    }

    @Test
    public void rejectsNegativeAmounts() {
        rejected("-100");
        rejected("INR -100");
    }

    @Test
    public void rejectsImpossibleDigitGrouping() {
        rejected("1,2,3");
        rejected("1,00,00");
        rejected("12,3,456");
        rejected(",100");
        rejected("100,");
    }

    @Test
    public void rejectsAbsurdlyLongDigitStrings() {
        rejected("12345678901234567890");
    }

    // ---------- finding an amount inside a message ----------

    @Test
    public void findsTheAmountInsideAMessageBody() {
        String body = "Spent Card no. XX9911 INR 450.75 ONLINE PAYMENT Avl Lmt INR 90000.00";
        assertEquals(45075L, MoneyParser.findFirstPaise(body).getAsLong());
    }

    @Test
    public void findsTheFirstAmountWhenSeveralArePresent() {
        String body = "Debit INR 100.00 then INR 200.00";
        assertEquals(10000L, MoneyParser.findFirstPaise(body).getAsLong());
    }

    @Test
    public void doesNotMistakeCardDigitsForMoney() {
        // No currency marker anywhere, so there is no amount to find.
        String body = "OTP for txn on card XX7310 at MERCHANT on 06-12-26 21:03:32";
        assertFalse(MoneyParser.findFirstPaise(body).isPresent());
    }

    @Test
    public void doesNotTreatRsInsideAWordAsCurrency() {
        assertFalse(MoneyParser.findFirstPaise("valid for 24hrs 500 only").isPresent());
    }

    @Test
    public void findReturnsEmptyForNullOrEmptyBody() {
        assertFalse(MoneyParser.findFirstPaise(null).isPresent());
        assertFalse(MoneyParser.findFirstPaise("").isPresent());
    }

    // ---------- formatting ----------

    @Test
    public void formatsWithIndianGrouping() {
        assertEquals("₹1,499.00", MoneyParser.format(149900L));
        assertEquals("₹12,34,567.89", MoneyParser.format(123456789L));
        assertEquals("₹1,00,000.00", MoneyParser.format(10000000L));
        assertEquals("₹999.00", MoneyParser.format(99900L));
    }

    @Test
    public void formatsSubRupeeAmounts() {
        assertEquals("₹0.05", MoneyParser.format(5L));
        assertEquals("₹0.50", MoneyParser.format(50L));
        assertEquals("₹0.00", MoneyParser.format(0L));
    }

    @Test
    public void formatAndParseAreInverses() {
        for (long value : new long[]{0L, 1L, 99L, 100L, 149900L, 10000000L, 123456789L}) {
            String formatted = MoneyParser.format(value);
            assertEquals("round trip failed for " + formatted,
                    value, paise(formatted.replace("₹", "")));
        }
    }
}
