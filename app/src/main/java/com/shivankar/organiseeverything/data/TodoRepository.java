package com.shivankar.organiseeverything.data;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;

import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Keeps writes off the main thread. Writes are fire-and-forget: Room pushes a
 * fresh list through {@link #observeAll()} once the transaction commits, so
 * there is nothing for the caller to wait on.
 *
 * <p>Single-threaded on purpose, so writes apply in the order they were made.
 */
public class TodoRepository {

    private final TodoDao dao;
    private final Executor io;

    /** Non-null only when this instance created the executor and must close it. */
    @Nullable
    private final ExecutorService owned;

    public TodoRepository(@NonNull TodoDao dao) {
        ExecutorService service = Executors.newSingleThreadExecutor();
        this.dao = dao;
        this.io = service;
        this.owned = service;
    }

    /** Test seam: a same-thread executor makes the write path assertable. */
    public TodoRepository(@NonNull TodoDao dao, @NonNull Executor io) {
        this.dao = dao;
        this.io = io;
        this.owned = null;
    }

    public LiveData<List<TodoItem>> observeAll() {
        return dao.observeAll();
    }

    /** Blank titles are dropped rather than stored as empty rows. */
    public void add(@NonNull String title) {
        String trimmed = title.trim();
        if (trimmed.isEmpty()) {
            return;
        }
        io.execute(() -> dao.insert(TodoItem.of(trimmed)));
    }

    public void setDone(long id, boolean done) {
        io.execute(() -> dao.setDone(id, done));
    }

    /** A rename to blank is ignored, so an item cannot be emptied by accident. */
    public void rename(long id, @NonNull String title) {
        String trimmed = title.trim();
        if (trimmed.isEmpty()) {
            return;
        }
        io.execute(() -> dao.rename(id, trimmed));
    }

    public void delete(long id) {
        io.execute(() -> dao.deleteById(id));
    }

    /** Called when the owning ViewModel is cleared. */
    public void shutdown() {
        if (owned != null) {
            owned.shutdown();
        }
    }
}
