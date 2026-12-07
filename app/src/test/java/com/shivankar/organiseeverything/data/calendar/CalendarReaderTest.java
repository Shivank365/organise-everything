package com.shivankar.organiseeverything.data.calendar;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.database.MatrixCursor;
import android.provider.CalendarContract;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.List;

/**
 * Feeds {@link CalendarReader} a cursor shaped exactly like the calendar
 * provider's, so the filtering is tested without a calendar, an account or a
 * device.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class CalendarReaderTest {

    private static final int DECLINED = CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED;
    private static final int ACCEPTED = CalendarContract.Attendees.ATTENDEE_STATUS_ACCEPTED;
    private static final int CANCELED = CalendarContract.Events.STATUS_CANCELED;
    private static final int CONFIRMED = CalendarContract.Events.STATUS_CONFIRMED;

    private final MatrixCursor cursor = new MatrixCursor(CalendarReader.PROJECTION);

    private void row(long id, String title, long begin, long end, int allDay,
                     String location, String calendar, Integer selfStatus, Integer status) {
        cursor.addRow(new Object[]{
                id, title, begin, end, allDay, location, calendar, selfStatus, status});
    }

    @Test
    public void keepsAnOrdinaryTimedMeeting() {
        row(1L, "Standup", 1000L, 2000L, 0, "Room 4", "Work", ACCEPTED, CONFIRMED);

        List<Meeting> meetings = CalendarReader.mapAndFilter(cursor);

        assertEquals(1, meetings.size());
        Meeting m = meetings.get(0);
        assertEquals(1L, m.eventId);
        assertEquals("Standup", m.title);
        assertEquals(1000L, m.beginMillis);
        assertEquals(2000L, m.endMillis);
        assertEquals("Room 4", m.location);
        assertEquals("Work", m.calendarName);
    }

    @Test
    public void dropsAllDayEntries() {
        row(1L, "Diwali", 0L, 86_400_000L, 1, null, "Holidays", null, CONFIRMED);
        row(2L, "Someone's birthday", 0L, 86_400_000L, 1, null, "Birthdays", null, null);

        assertTrue("all-day entries are not meetings",
                CalendarReader.mapAndFilter(cursor).isEmpty());
    }

    @Test
    public void dropsDeclinedInvitations() {
        row(1L, "Optional sync", 1000L, 2000L, 0, null, "Work", DECLINED, CONFIRMED);

        assertTrue(CalendarReader.mapAndFilter(cursor).isEmpty());
    }

    @Test
    public void dropsCancelledEvents() {
        row(1L, "Cancelled review", 1000L, 2000L, 0, null, "Work", ACCEPTED, CANCELED);

        assertTrue(CalendarReader.mapAndFilter(cursor).isEmpty());
    }

    @Test
    public void keepsInvitationsNotYetAnswered() {
        // A null self-status is normal for an event you created yourself.
        row(1L, "Own meeting", 1000L, 2000L, 0, null, "Work", null, null);

        assertEquals(1, CalendarReader.mapAndFilter(cursor).size());
    }

    @Test
    public void blankTitleAndLocationBecomeNull() {
        row(1L, "", 1000L, 2000L, 0, "   ", "Work", ACCEPTED, CONFIRMED);

        Meeting m = CalendarReader.mapAndFilter(cursor).get(0);
        assertNull("the UI supplies its own placeholder", m.title);
        assertNull(m.location);
    }

    @Test
    public void resultsAreSortedByStartTimeEvenIfTheCursorIsNot() {
        row(3L, "Third", 3000L, 3500L, 0, null, "Work", ACCEPTED, CONFIRMED);
        row(1L, "First", 1000L, 1500L, 0, null, "Work", ACCEPTED, CONFIRMED);
        row(2L, "Second", 2000L, 2500L, 0, null, "Work", ACCEPTED, CONFIRMED);

        List<Meeting> meetings = CalendarReader.mapAndFilter(cursor);

        assertEquals("First", meetings.get(0).title);
        assertEquals("Second", meetings.get(1).title);
        assertEquals("Third", meetings.get(2).title);
    }

    @Test
    public void mixedDayKeepsOnlyTheMeetings() {
        row(1L, "Public holiday", 0L, 86_400_000L, 1, null, "Holidays", null, CONFIRMED);
        row(2L, "Standup", 1000L, 2000L, 0, null, "Work", ACCEPTED, CONFIRMED);
        row(3L, "Declined 1:1", 3000L, 4000L, 0, null, "Work", DECLINED, CONFIRMED);
        row(4L, "Design review", 5000L, 6000L, 0, null, "Work", null, null);

        List<Meeting> meetings = CalendarReader.mapAndFilter(cursor);

        assertEquals(2, meetings.size());
        assertEquals("Standup", meetings.get(0).title);
        assertEquals("Design review", meetings.get(1).title);
    }

    @Test
    public void nullCursorYieldsEmptyListRatherThanThrowing() {
        assertTrue(CalendarReader.mapAndFilter(null).isEmpty());
    }

    @Test
    public void isHidden_coversEachRuleIndependently() {
        assertTrue(CalendarReader.isHidden(true, ACCEPTED, CONFIRMED));
        assertTrue(CalendarReader.isHidden(false, DECLINED, CONFIRMED));
        assertTrue(CalendarReader.isHidden(false, ACCEPTED, CANCELED));
        assertFalse(CalendarReader.isHidden(false, ACCEPTED, CONFIRMED));
    }
}
