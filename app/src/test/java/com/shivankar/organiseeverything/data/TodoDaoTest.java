package com.shivankar.organiseeverything.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.List;

/**
 * Exercises the DAO against a real in-memory Room database. Robolectric is
 * what makes this run under {@code ./gradlew test} instead of needing a device.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class TodoDaoTest {

    private AppDatabase db;
    private TodoDao dao;

    @Before
    public void openDatabase() {
        db = Room.inMemoryDatabaseBuilder(
                        ApplicationProvider.getApplicationContext(), AppDatabase.class)
                .allowMainThreadQueries()
                .build();
        dao = db.todoDao();
    }

    @After
    public void closeDatabase() {
        db.close();
    }

    private static TodoItem item(String title, boolean done, long createdAt) {
        TodoItem i = new TodoItem();
        i.title = title;
        i.done = done;
        i.createdAt = createdAt;
        return i;
    }

    @Test
    public void insert_returnsIdAndStoresTheRow() {
        long id = dao.insert(item("Renew passport", false, 1_000L));

        assertTrue("autoGenerate should hand back a positive id", id > 0);
        TodoItem stored = dao.findById(id);
        assertEquals("Renew passport", stored.title);
        assertFalse(stored.done);
        assertEquals(1_000L, stored.createdAt);
    }

    @Test
    public void setDone_flipsOnlyTheTargetRow() {
        long first = dao.insert(item("Book dentist", false, 1_000L));
        long second = dao.insert(item("Pay rent", false, 2_000L));

        dao.setDone(first, true);

        assertTrue(dao.findById(first).done);
        assertFalse("the other row must be untouched", dao.findById(second).done);
    }

    @Test
    public void setDone_isReversible() {
        long id = dao.insert(item("Call bank", false, 1_000L));

        dao.setDone(id, true);
        dao.setDone(id, false);

        assertFalse(dao.findById(id).done);
    }

    @Test
    public void rename_changesTheTitleAndNothingElse() {
        long id = dao.insert(item("Buy milk", true, 5_000L));

        dao.rename(id, "Buy oat milk");

        TodoItem stored = dao.findById(id);
        assertEquals("Buy oat milk", stored.title);
        assertTrue("done must survive a rename", stored.done);
        assertEquals("createdAt must survive a rename", 5_000L, stored.createdAt);
    }

    @Test
    public void deleteById_removesOnlyThatRow() {
        long doomed = dao.insert(item("Cancel subscription", false, 1_000L));
        long keeper = dao.insert(item("File taxes", false, 2_000L));

        dao.deleteById(doomed);

        assertNull(dao.findById(doomed));
        assertEquals("File taxes", dao.findById(keeper).title);
        assertEquals(1, dao.getAllOnce().size());
    }

    @Test
    public void getAllOnce_putsOpenItemsFirstThenNewestFirst() {
        dao.insert(item("oldest open", false, 100L));
        dao.insert(item("newest open", false, 300L));
        dao.insert(item("finished", true, 200L));

        List<TodoItem> ordered = dao.getAllOnce();

        assertEquals(3, ordered.size());
        assertEquals("newest open", ordered.get(0).title);
        assertEquals("oldest open", ordered.get(1).title);
        assertEquals("done items sink to the bottom", "finished", ordered.get(2).title);
    }

    @Test
    public void emptyTable_returnsEmptyListNotNull() {
        assertTrue(dao.getAllOnce().isEmpty());
    }
}
