package com.shivankar.organiseeverything.data.sms;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;

import com.shivankar.organiseeverything.data.parse.Direction;

import org.junit.Test;

/** Fixtures invent every reference, amount and account number. */
public class MessageKeyTest {

    private static final String BODY =
            "INR 450.00 debited from A/c no. XX4903 on 06-12-26 UPI/P2A/123456789012/PAYEE";

    @Test
    public void theSameMessageReadTwiceGivesTheSameKey() {
        assertEquals(
                MessageKey.forTransaction("AXISBK", Direction.DEBIT, "123456789012", BODY, 1000L),
                MessageKey.forTransaction("AXISBK", Direction.DEBIT, "123456789012", BODY, 1000L));
    }

    @Test
    public void aReferenceKeyIgnoresTheTimestampEntirely() {
        // The reference is stable where a timestamp is not: the same message
        // read on two different days must not produce two rows.
        assertEquals(
                MessageKey.forTransaction("AXISBK", Direction.DEBIT, "123456789012", BODY, 1000L),
                MessageKey.forTransaction(
                        "AXISBK", Direction.DEBIT, "123456789012", BODY, 999_000_000L));
    }

    @Test
    public void bothLegsOfATransferKeepSeparateKeys() {
        // The load-bearing case. Both legs of an internal transfer carry the
        // same UPI reference. Keying on the reference alone would collapse the
        // pair that transfer detection depends on.
        assertNotEquals(
                MessageKey.forTransaction("AXISBK", Direction.DEBIT, "123456789012", BODY, 1000L),
                MessageKey.forTransaction("AXISBK", Direction.CREDIT, "123456789012", BODY, 1000L));
    }

    @Test
    public void twoBanksWithTheSameReferenceKeepSeparateKeys() {
        assertNotEquals(
                MessageKey.forTransaction("AXISBK", Direction.DEBIT, "123456789012", BODY, 1000L),
                MessageKey.forTransaction("HDFCBK", Direction.DEBIT, "123456789012", BODY, 1000L));
    }

    @Test
    public void theEntityCodeIsCaseFolded() {
        assertEquals(
                MessageKey.forTransaction("AXISBK", Direction.DEBIT, "123456789012", BODY, 1000L),
                MessageKey.forTransaction("axisbk", Direction.DEBIT, "123456789012", BODY, 1000L));
    }

    @Test
    public void aBlankReferenceFallsBackToTheBody() {
        String blank = MessageKey.forTransaction("AXISBK", Direction.DEBIT, "  ", BODY, 1000L);
        String absent = MessageKey.forTransaction("AXISBK", Direction.DEBIT, null, BODY, 1000L);

        assertEquals(absent, blank);
    }

    @Test
    public void withoutAReferenceWhitespaceAndCaseDoNotMatter() {
        assertEquals(
                MessageKey.forTransaction("AXISBK", Direction.DEBIT, null,
                        "Rs 100.00 debited", 1000L),
                MessageKey.forTransaction("AXISBK", Direction.DEBIT, null,
                        "  rs 100.00   DEBITED ", 1000L));
    }

    @Test
    public void withoutAReferenceTimestampsInsideOneMinuteCollapse() {
        // The same message reaching us by two paths can differ by milliseconds.
        long base = 1_765_000_020_000L;
        assertEquals(
                MessageKey.forTransaction("AXISBK", Direction.DEBIT, null, "Rs 100 debited", base),
                MessageKey.forTransaction(
                        "AXISBK", Direction.DEBIT, null, "Rs 100 debited", base + 5_000L));
    }

    @Test
    public void withoutAReferenceDifferentMinutesStaySeparate() {
        // Two identical standing debits a day apart are two expenses.
        long base = 1_765_000_020_000L;
        assertNotEquals(
                MessageKey.forTransaction("AXISBK", Direction.DEBIT, null, "Rs 100 debited", base),
                MessageKey.forTransaction("AXISBK", Direction.DEBIT, null, "Rs 100 debited",
                        base + 86_400_000L));
    }

    @Test
    public void roundingToTheMinuteWorksBelowTheEpoch() {
        // Math.floorDiv, not integer division: -1 must floor to -60000.
        assertEquals(-60_000L, MessageKey.roundToMinute(-1L));
        assertEquals(0L, MessageKey.roundToMinute(59_999L));
        assertEquals(60_000L, MessageKey.roundToMinute(60_001L));
    }

    @Test
    public void aReviewKeyNeverCollidesWithATransactionKey() {
        assertNotEquals(
                MessageKey.forTransaction("AXISBK", Direction.DEBIT, null, BODY, 1000L),
                MessageKey.forReview("AXISBK", BODY, 1000L));
    }

    @Test
    public void theKeyIsAHexDigest() {
        String key = MessageKey.forTransaction("AXISBK", Direction.DEBIT, "1", BODY, 0L);

        assertEquals(64, key.length());
        assertEquals(key, key.replaceAll("[^0-9a-f]", ""));
    }

    @Test
    public void aNullBodyDoesNotBlowUp() {
        assertEquals(64,
                MessageKey.forTransaction("AXISBK", Direction.DEBIT, null, null, 0L).length());
    }
}
