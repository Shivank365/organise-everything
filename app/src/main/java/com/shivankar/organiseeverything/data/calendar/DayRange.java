package com.shivankar.organiseeverything.data.calendar;

import androidx.annotation.NonNull;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/**
 * Half-open range covering one local day: {@code [start, end)}.
 *
 * <p>Computed from a supplied instant and zone rather than reading the clock
 * itself, so the boundary behaviour can be tested — including the days a
 * daylight-saving change makes 23 or 25 hours long.
 */
public final class DayRange {

    public final long startMillis;

    /** Exclusive: midnight that begins the next day. */
    public final long endMillis;

    private DayRange(long startMillis, long endMillis) {
        this.startMillis = startMillis;
        this.endMillis = endMillis;
    }

    @NonNull
    public static DayRange of(@NonNull LocalDate day, @NonNull ZoneId zone) {
        long start = day.atStartOfDay(zone).toInstant().toEpochMilli();
        long end = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli();
        return new DayRange(start, end);
    }

    @NonNull
    public static DayRange today(long nowMillis, @NonNull ZoneId zone) {
        return of(Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate(), zone);
    }

    public boolean contains(long millis) {
        return millis >= startMillis && millis < endMillis;
    }

    public long lengthMillis() {
        return endMillis - startMillis;
    }
}
