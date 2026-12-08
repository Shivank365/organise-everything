package com.shivankar.organiseeverything.data;

import androidx.annotation.NonNull;

import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;

/**
 * Half-open range covering one local month: {@code [start, end)}.
 *
 * <p>Half-open on purpose, as {@link com.shivankar.organiseeverything.data.calendar.DayRange}
 * is. A transaction stamped at the exact millisecond a month begins belongs to
 * that month and to no other, and an inclusive end would put midnight on the
 * first of the month in two totals at once.
 *
 * <p>Computed from a supplied instant and zone rather than from the clock, so
 * the boundaries can be tested — including February, a leap year, and the
 * months a daylight-saving change makes an hour short.
 */
public final class MonthRange {

    @NonNull
    public final YearMonth month;

    public final long startMillis;

    /** Exclusive: the midnight that begins the next month. */
    public final long endMillis;

    @NonNull
    private final ZoneId zone;

    private MonthRange(@NonNull YearMonth month, @NonNull ZoneId zone,
                       long startMillis, long endMillis) {
        this.month = month;
        this.zone = zone;
        this.startMillis = startMillis;
        this.endMillis = endMillis;
    }

    @NonNull
    public static MonthRange of(@NonNull YearMonth month, @NonNull ZoneId zone) {
        long start = month.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli();
        long end = month.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli();
        return new MonthRange(month, zone, start, end);
    }

    @NonNull
    public static MonthRange current(long nowMillis, @NonNull ZoneId zone) {
        return of(YearMonth.from(Instant.ofEpochMilli(nowMillis).atZone(zone)), zone);
    }

    @NonNull
    public MonthRange previous() {
        return of(month.minusMonths(1), zone);
    }

    @NonNull
    public MonthRange next() {
        return of(month.plusMonths(1), zone);
    }

    public boolean contains(long millis) {
        return millis >= startMillis && millis < endMillis;
    }

    public long lengthMillis() {
        return endMillis - startMillis;
    }

    @NonNull
    @Override
    public String toString() {
        return month.toString();
    }
}
