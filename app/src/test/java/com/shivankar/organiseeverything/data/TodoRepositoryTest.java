package com.shivankar.organiseeverything.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.concurrent.Executor;

/**
 * The repository's own rules — trimming and refusing blanks — run on a
 * same-thread executor here, so there is no race to wait out.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class TodoRepositoryTest {

    /** Runs the task on the calling thread. */
    private static final Executor SAME_THREAD = Runnable::run;

    private AppDatabase db;
    private TodoDao dao;
    private TodoRepository repository;

    @Before
    public void openDatabase() {
        db = Room.inMemoryDatabaseBuilder(
                        ApplicationProvider.getApplicationContext(), AppDatabase.class)
                .allowMainThreadQueries()
                .build();
        dao = db.todoDao();
        repository = new TodoRepository(dao, SAME_THREAD);
    }

    @After
    public void closeDatabase() {
        repository.shutdown();
        db.close();
    }

    @Test
    public void add_storesTheItemWithSurroundingSpaceRemoved() {
        repository.add("   Water the plants  ");

        assertEquals(1, dao.getAllOnce().size());
        assertEquals("Water the plants", dao.getAllOnce().get(0).title);
    }

    @Test
    public void add_refusesBlankTitles() {
        repository.add("");
        repository.add("   ");
        repository.add("\n\t ");

        assertTrue("blank input must not create rows", dao.getAllOnce().isEmpty());
    }

    @Test
    public void add_stampsCreatedAt() {
        long before = System.currentTimeMillis();
        repository.add("Something");
        long after = System.currentTimeMillis();

        long createdAt = dao.getAllOnce().get(0).createdAt;
        assertTrue(createdAt >= before && createdAt <= after);
    }

    @Test
    public void rename_trimsAndRefusesBlank() {
        repository.add("Original");
        long id = dao.getAllOnce().get(0).id;

        repository.rename(id, "  Renamed  ");
        assertEquals("Renamed", dao.findById(id).title);

        repository.rename(id, "   ");
        assertEquals("a blank rename must be ignored", "Renamed", dao.findById(id).title);
    }

    @Test
    public void setDone_andDelete_reachTheDatabase() {
        repository.add("Transient");
        long id = dao.getAllOnce().get(0).id;

        repository.setDone(id, true);
        assertTrue(dao.findById(id).done);

        repository.setDone(id, false);
        assertFalse(dao.findById(id).done);

        repository.delete(id);
        assertTrue(dao.getAllOnce().isEmpty());
    }
}
