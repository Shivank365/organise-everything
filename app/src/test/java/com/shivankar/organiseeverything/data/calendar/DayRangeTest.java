package com.shivankar.organiseeverything.data.calendar;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.concurrent.TimeUnit;

/**
 * Plain JUnit: {@link DayRange} touches no Android class, so it needs no
 * emulator and no Robolectric.
 */
public class DayRangeTest {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static final ZoneId LONDON = ZoneId.of("Europe/London");

    private static long at(String isoInstant) {
        return Instant.parse(isoInstant).toEpochMilli();
    }

    @Test
    public void today_spansLocalMidnightToMidnight() {
        // 15:30 on 8 December in India.
        DayRange day = DayRange.today(at("2026-12-08T10:00:00Z"), IST);

        assertEquals(at("2026-12-07T18:30:00Z"), day.startMillis);
        assertEquals(at("2026-12-08T18:30:00Z"), day.endMillis);
    }

    @Test
    public void today_atLocalMidnightBelongsToTheDayStarting() {
        // Exactly 00:00 on 8 December, India.
        DayRange day = DayRange.today(at("2026-12-07T18:30:00Z"), IST);

        assertEquals(at("2026-12-07T18:30:00Z"), day.startMillis);
    }

    @Test
    public void today_oneMillisecondBeforeMidnightIsStillThePreviousDay() {
        DayRange day = DayRange.today(at("2026-12-07T18:29:59.999Z"), IST);

        assertEquals(at("2026-12-06T18:30:00Z"), day.startMillis);
        assertEquals(at("2026-12-07T18:30:00Z"), day.endMillis);
    }

    @Test
    public void contains_isStartInclusiveAndEndExclusive() {
        DayRange day = DayRange.today(at("2026-12-08T10:00:00Z"), IST);

        assertTrue(day.contains(day.startMillis));
        assertTrue(day.contains(day.endMillis - 1));
        assertFalse("midnight belongs to the next day", day.contains(day.endMillis));
        assertFalse(day.contains(day.startMillis - 1));
    }

    @Test
    public void springForwardDayIsTwentyThreeHoursLong() {
        // UK clocks go forward on 29 March 2026.
        DayRange day = DayRange.of(LocalDate.of(2026, 3, 29), LONDON);

        assertEquals(TimeUnit.HOURS.toMillis(23), day.lengthMillis());
    }

    @Test
    public void autumnBackDayIsTwentyFiveHoursLong() {
        // UK clocks go back on 25 October 2026.
        DayRange day = DayRange.of(LocalDate.of(2026, 10, 25), LONDON);

        assertEquals(TimeUnit.HOURS.toMillis(25), day.lengthMillis());
    }

    @Test
    public void indiaHasNoDaylightSavingSoEveryDayIsTwentyFourHours() {
        assertEquals(TimeUnit.HOURS.toMillis(24),
                DayRange.of(LocalDate.of(2026, 3, 29), IST).lengthMillis());
        assertEquals(TimeUnit.HOURS.toMillis(24),
                DayRange.of(LocalDate.of(2026, 10, 25), IST).lengthMillis());
    }
}
