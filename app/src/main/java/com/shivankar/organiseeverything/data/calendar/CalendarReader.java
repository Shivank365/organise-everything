package com.shivankar.organiseeverything.data.calendar;

import android.content.ContentResolver;
import android.content.ContentUris;
import android.database.Cursor;
import android.net.Uri;
import android.provider.CalendarContract;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Reads today's meetings from the device's calendar provider.
 *
 * <p>Queries {@code Instances} rather than {@code Events}, because Instances
 * expands recurring events into the concrete occurrences that fall inside the
 * window. Querying Events would return the recurrence rule and miss today's
 * occurrence of a weekly meeting entirely.
 *
 * <p>Nothing is written, and nothing read here is persisted.
 */
public class CalendarReader {

    private static final String TAG = "CalendarReader";

    @VisibleForTesting
    public static final String[] PROJECTION = {
            CalendarContract.Instances.EVENT_ID,
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY,
            CalendarContract.Instances.EVENT_LOCATION,
            CalendarContract.Instances.CALENDAR_DISPLAY_NAME,
            CalendarContract.Instances.SELF_ATTENDEE_STATUS,
            CalendarContract.Instances.STATUS,
    };

    @VisibleForTesting public static final int COL_EVENT_ID = 0;
    @VisibleForTesting public static final int COL_TITLE = 1;
    @VisibleForTesting public static final int COL_BEGIN = 2;
    @VisibleForTesting public static final int COL_END = 3;
    @VisibleForTesting public static final int COL_ALL_DAY = 4;
    @VisibleForTesting public static final int COL_LOCATION = 5;
    @VisibleForTesting public static final int COL_CALENDAR_NAME = 6;
    @VisibleForTesting public static final int COL_SELF_STATUS = 7;
    @VisibleForTesting public static final int COL_STATUS = 8;

    /**
     * @return today's meetings, soonest first, or an empty list if the calendar
     *         cannot be read. Never null.
     */
    @NonNull
    public List<Meeting> read(@NonNull ContentResolver resolver, @NonNull DayRange day) {
        Uri.Builder uri = CalendarContract.Instances.CONTENT_URI.buildUpon();
        ContentUris.appendId(uri, day.startMillis);
        ContentUris.appendId(uri, day.endMillis);

        try (Cursor cursor = resolver.query(
                uri.build(), PROJECTION, null, null,
                CalendarContract.Instances.BEGIN + " ASC")) {
            return mapAndFilter(cursor);
        } catch (SecurityException e) {
            // The permission can be revoked while the app is running.
            Log.w(TAG, "Calendar permission not held");
            return Collections.emptyList();
        }
    }

    /**
     * Turns a cursor over {@link #PROJECTION} into meetings worth showing.
     * Separated from the query so it can be tested against a MatrixCursor
     * without a provider.
     */
    @NonNull
    @VisibleForTesting
    public static List<Meeting> mapAndFilter(@Nullable Cursor cursor) {
        List<Meeting> meetings = new ArrayList<>();
        if (cursor == null) {
            return meetings;
        }
        while (cursor.moveToNext()) {
            boolean allDay = cursor.getInt(COL_ALL_DAY) != 0;
            int selfStatus = cursor.isNull(COL_SELF_STATUS) ? 0 : cursor.getInt(COL_SELF_STATUS);
            int status = cursor.isNull(COL_STATUS) ? 0 : cursor.getInt(COL_STATUS);
            if (isHidden(allDay, selfStatus, status)) {
                continue;
            }
            meetings.add(new Meeting(
                    cursor.getLong(COL_EVENT_ID),
                    blankToNull(cursor.getString(COL_TITLE)),
                    cursor.getLong(COL_BEGIN),
                    cursor.getLong(COL_END),
                    blankToNull(cursor.getString(COL_LOCATION)),
                    blankToNull(cursor.getString(COL_CALENDAR_NAME))));
        }
        // The provider is asked for this order, but a sort here means the rest
        // of the app does not depend on the provider honouring it.
        Collections.sort(meetings, Comparator.comparingLong(m -> m.beginMillis));
        return meetings;
    }

    /**
     * All-day entries are not meetings — they are the birthdays and holidays
     * that would otherwise swamp the list. A declined invitation is not
     * something to attend, and a cancelled event is not happening at all.
     */
    @VisibleForTesting
    public static boolean isHidden(boolean allDay, int selfAttendeeStatus, int eventStatus) {
        return allDay
                || selfAttendeeStatus == CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED
                || eventStatus == CalendarContract.Events.STATUS_CANCELED;
    }

    @Nullable
    private static String blankToNull(@Nullable String value) {
        return value == null || value.trim().isEmpty() ? null : value;
    }
}
