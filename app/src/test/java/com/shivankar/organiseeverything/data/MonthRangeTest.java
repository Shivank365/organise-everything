package com.shivankar.organiseeverything.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.concurrent.TimeUnit;

/** Month boundaries, computed from a supplied instant so they can be tested. */
public class MonthRangeTest {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    private static long millis(String isoLocal, ZoneId zone) {
        return ZonedDateTime.of(java.time.LocalDateTime.parse(isoLocal), zone)
                .toInstant().toEpochMilli();
    }

    @Test
    public void startsAtMidnightOnTheFirst() {
        MonthRange range = MonthRange.of(YearMonth.of(2026, 11), IST);

        assertEquals(millis("2026-11-01T00:00:00", IST), range.startMillis);
    }

    @Test
    public void endsAtMidnightOnTheFirstOfTheNextMonth() {
        MonthRange range = MonthRange.of(YearMonth.of(2026, 11), IST);

        assertEquals(millis("2026-12-01T00:00:00", IST), range.endMillis);
    }

    @Test
    public void theEndIsExclusive() {
        MonthRange november = MonthRange.of(YearMonth.of(2026, 11), IST);
        long decemberFirst = millis("2026-12-01T00:00:00", IST);

        assertFalse("midnight on the first belongs to December alone",
                november.contains(decemberFirst));
        assertTrue(MonthRange.of(YearMonth.of(2026, 12), IST).contains(decemberFirst));
    }

    @Test
    public void theStartIsInclusive() {
        MonthRange range = MonthRange.of(YearMonth.of(2026, 11), IST);

        assertTrue(range.contains(range.startMillis));
    }

    @Test
    public void aThirtyOneDayMonthIsThirtyOneDaysLong() {
        assertEquals(TimeUnit.DAYS.toMillis(31),
                MonthRange.of(YearMonth.of(2026, 12), IST).lengthMillis());
    }

    @Test
    public void februaryIsTwentyEightDays_andTwentyNineInALeapYear() {
        assertEquals(TimeUnit.DAYS.toMillis(28),
                MonthRange.of(YearMonth.of(2026, 2), IST).lengthMillis());
        assertEquals(TimeUnit.DAYS.toMillis(29),
                MonthRange.of(YearMonth.of(2028, 2), IST).lengthMillis());
    }

    @Test
    public void aMonthWithADaylightSavingJumpIsShort() {
        // India has no daylight saving, so the arithmetic is only exercised by
        // a zone that does. A month assumed to be a whole number of days would
        // be an hour wrong here, and the last hour of it would fall outside.
        ZoneId newYork = ZoneId.of("America/New_York");
        MonthRange march = MonthRange.of(YearMonth.of(2026, 3), newYork);

        assertEquals(TimeUnit.DAYS.toMillis(31) - TimeUnit.HOURS.toMillis(1),
                march.lengthMillis());
    }

    @Test
    public void previousAndNextCrossAYearBoundary() {
        MonthRange january = MonthRange.of(YearMonth.of(2026, 1), IST);

        assertEquals(YearMonth.of(2025, 12), january.previous().month);
        assertEquals(YearMonth.of(2026, 2), january.next().month);
    }

    @Test
    public void previousMonthEndsWhereThisOneBegins() {
        MonthRange november = MonthRange.of(YearMonth.of(2026, 11), IST);

        assertEquals("no gap and no overlap between months",
                november.startMillis, november.previous().endMillis);
    }

    @Test
    public void currentIsTheMonthContainingTheGivenInstant() {
        long instant = millis("2026-11-20T17:16:13", IST);

        assertEquals(YearMonth.of(2026, 11), MonthRange.current(instant, IST).month);
    }

    @Test
    public void currentDependsOnTheZone() {
        // 19:30 UTC on the 31st is still the afternoon of the 31st in New York
        // but past midnight in India: which month a timestamp belongs to is a
        // local question, which is why the zone is passed in rather than read
        // from the default.
        long instant = Instant.parse("2026-10-31T19:30:00Z").toEpochMilli();

        assertEquals(YearMonth.of(2026, 10),
                MonthRange.current(instant, ZoneId.of("America/New_York")).month);
        assertEquals(YearMonth.of(2026, 11), MonthRange.current(instant, IST).month);
    }

    @Test
    public void previousAndNextKeepTheZone() {
        ZoneId newYork = ZoneId.of("America/New_York");
        MonthRange april = MonthRange.of(YearMonth.of(2026, 4), newYork);

        assertEquals("stepping months must not quietly fall back to the default zone",
                MonthRange.of(YearMonth.of(2026, 3), newYork).startMillis,
                april.previous().startMillis);
    }
}
