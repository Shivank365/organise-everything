package com.shivankar.organiseeverything.data.parse;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Month;
import java.util.Optional;

public class DateParserTest {

    private static LocalDate date(String text) {
        Optional<LocalDate> parsed = DateParser.date(text);
        assertTrue("expected " + text + " to parse", parsed.isPresent());
        return parsed.get();
    }

    private static void rejected(String text) {
        assertFalse("expected " + text + " to be rejected", DateParser.dateTime(text).isPresent());
    }

    // ---------- accepted forms ----------

    @Test
    public void parsesTwoDigitYearAsThisCentury() {
        assertEquals(LocalDate.of(2026, 12, 6), date("06-12-26"));
    }

    @Test
    public void parsesUnpaddedDayAndMonth() {
        assertEquals(LocalDate.of(2026, 2, 6), date("6-2-26"));
    }

    @Test
    public void parsesFourDigitYear() {
        assertEquals(LocalDate.of(2026, 12, 6), date("06-12-2026"));
    }

    @Test
    public void parsesSlashSeparators() {
        assertEquals(LocalDate.of(2026, 12, 6), date("06/12/26"));
        assertEquals(LocalDate.of(2026, 12, 6), date("06/12/2026"));
    }

    @Test
    public void parsesThreeLetterMonthNames() {
        assertEquals(LocalDate.of(2026, 12, 6), date("06-Dec-26"));
        assertEquals(LocalDate.of(2026, 12, 6), date("06-Dec-2026"));
        assertEquals(LocalDate.of(2026, 12, 6), date("06 Dec 26"));
        assertEquals(LocalDate.of(2026, 12, 6), date("06 Dec 2026"));
    }

    @Test
    public void monthNamesAreCaseInsensitive() {
        assertEquals(LocalDate.of(2026, 12, 6), date("06-DEC-26"));
        assertEquals(LocalDate.of(2026, 12, 6), date("06-dec-26"));
    }

    @Test
    public void parsesIsoOrder() {
        assertEquals(LocalDate.of(2026, 12, 6), date("2026-12-06"));
    }

    // ---------- the ambiguity that matters ----------

    @Test
    public void dayComesFirst() {
        // 06-12-26 is the sixth of December. Reading it as 12 June would
        // misdate a third of every year without ever failing loudly.
        assertEquals(Month.DECEMBER, date("06-12-26").getMonth());
        assertEquals(6, date("06-12-26").getDayOfMonth());
    }

    // ---------- time ----------

    @Test
    public void parsesDateWithFullTime() {
        assertEquals(LocalDateTime.of(2026, 12, 6, 21, 3, 32),
                DateParser.dateTime("06-12-26 21:03:32").get());
    }

    @Test
    public void parsesDateWithHoursAndMinutesOnly() {
        assertEquals(LocalDateTime.of(2026, 12, 6, 21, 3, 0),
                DateParser.dateTime("06-12-26 21:03").get());
    }

    @Test
    public void aDateWithoutATimeIsMidnight() {
        assertEquals(LocalDateTime.of(2026, 12, 6, 0, 0, 0),
                DateParser.dateTime("06-12-26").get());
    }

    // ---------- strictness ----------

    @Test
    public void rejectsDaysThatDoNotExist() {
        // Lenient resolution would roll this forward to 3 March.
        rejected("31-02-26");
        rejected("30-02-2026");
        rejected("32-01-26");
    }

    @Test
    public void rejectsMonthsThatDoNotExist() {
        rejected("06-13-26");
        rejected("06-00-26");
    }

    @Test
    public void acceptsAGenuineLeapDayAndRejectsAFalseOne() {
        assertEquals(LocalDate.of(2028, 2, 29), date("29-02-2028"));
        rejected("29-02-2026");
    }

    @Test
    public void rejectsNonsense() {
        rejected(null);
        rejected("");
        rejected("   ");
        rejected("abc");
        rejected("06-12");
        rejected("12345678");
        rejected("06-Dez-26");
    }

    @Test
    public void rejectsImpossibleTimes() {
        rejected("06-12-26 25:00:00");
        rejected("06-12-26 21:60");
    }

    // ---------- finding a date inside a message ----------

    @Test
    public void findsTheDateInsideAMessageBody() {
        String body = "OTP for txn of INR 1,499.00 on card XX9911 at MERCHANT on 06-12-26 21:03:32.";
        assertEquals(LocalDateTime.of(2026, 12, 6, 21, 3, 32),
                DateParser.findFirst(body).get());
    }

    @Test
    public void findsAMonthNameDateInsideAMessageBody() {
        String body = "Payment of INR 500.00 credited on 06-Dec-26 to your account.";
        assertEquals(LocalDate.of(2026, 12, 6), DateParser.findFirst(body).get().toLocalDate());
    }

    @Test
    public void findsTheFirstDateWhenSeveralArePresent() {
        String body = "Due 06-12-26, paid 08-12-26";
        assertEquals(LocalDate.of(2026, 12, 6), DateParser.findFirst(body).get().toLocalDate());
    }

    @Test
    public void skipsCandidatesThatAreNotRealDates() {
        // The first candidate is impossible, so the parser must move on
        // rather than give up.
        String body = "ref 99/99/99 dated 06-12-26";
        assertEquals(LocalDate.of(2026, 12, 6), DateParser.findFirst(body).get().toLocalDate());
    }

    @Test
    public void findReturnsEmptyWhenThereIsNoDate() {
        assertFalse(DateParser.findFirst("no date here at all").isPresent());
        assertFalse(DateParser.findFirst(null).isPresent());
    }

    @Test
    public void acceptsAxisCommaBetweenDateAndTime() {
        assertEquals(LocalDateTime.of(2026, 12, 6, 21, 3, 32),
                DateParser.dateTime("06-12-26, 21:03:32").get());
        assertEquals(LocalDateTime.of(2026, 12, 6, 21, 3, 0),
                DateParser.dateTime("06-12-26, 21:03").get());
    }

    @Test
    public void findsACommaSeparatedTimestampInsideABody() {
        String body = "INR 450.00 debited from A/c no. XX4903 on 06-12-26, 21:03:32.";
        assertEquals(LocalDateTime.of(2026, 12, 6, 21, 3, 32),
                DateParser.findFirst(body).get());
    }

    @Test
    public void aStrayCommaWithoutATimeIsStillRejected() {
        rejected("06-12-26,");
    }

    @Test
    public void readsHdfcsRunTogetherDateAndTime() {
        assertEquals(LocalDateTime.of(2026, 11, 5, 14, 22, 9),
                DateParser.dateTime("2026-11-05:14:22:09").get());
    }

    @Test
    public void findsHdfcsRunTogetherStampInsideAMessage() {
        // The bare ISO date would match first and throw the time away, so the
        // candidate pattern has to offer this form before the short one.
        assertEquals(LocalDateTime.of(2026, 11, 5, 14, 22, 9),
                DateParser.findFirst(
                        "Rs.187 spent on HDFC Bank Card x9034 at EXAMPLE MART "
                                + "on 2026-11-05:14:22:09.Not U? Call 18000000000").get());
    }

    @Test
    public void aDateAndATimeStillCannotRunTogetherWithNothingBetween() {
        // Giving HDFC its own formatter rather than making the separator
        // optional everywhere is what keeps this nonsense rejected.
        assertFalse(DateParser.dateTime("06-12-2621:03").isPresent());
    }
}
