package com.shivankar.organiseeverything.data.calendar;

import androidx.annotation.Nullable;

/**
 * One instance of a calendar event occurring today.
 *
 * <p>Read live from the calendar provider and never stored: the provider is
 * already the source of truth, and copying it would mean keeping a second one
 * in step.
 */
public final class Meeting {

    public final long eventId;

    /** Null when the event has no title; the UI supplies a placeholder. */
    @Nullable
    public final String title;

    public final long beginMillis;
    public final long endMillis;

    @Nullable
    public final String location;

    @Nullable
    public final String calendarName;

    public Meeting(long eventId,
                   @Nullable String title,
                   long beginMillis,
                   long endMillis,
                   @Nullable String location,
                   @Nullable String calendarName) {
        this.eventId = eventId;
        this.title = title;
        this.beginMillis = beginMillis;
        this.endMillis = endMillis;
        this.location = location;
        this.calendarName = calendarName;
    }
}
