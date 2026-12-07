package com.shivankar.organiseeverything.ui.todo;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;

import com.shivankar.organiseeverything.data.AppDatabase;
import com.shivankar.organiseeverything.data.TodoDao;
import com.shivankar.organiseeverything.data.TodoItem;
import com.shivankar.organiseeverything.data.TodoRepository;

import java.util.List;

/**
 * Survives rotation, so the list is not re-queried and the edit dialog's
 * target does not get lost.
 */
public class TodoViewModel extends AndroidViewModel {

    private final TodoRepository repository;
    private final LiveData<List<TodoItem>> items;

    public TodoViewModel(@NonNull Application application) {
        this(application, AppDatabase.get(application).todoDao());
    }

    /** Test seam: lets a test supply an in-memory DAO. */
    public TodoViewModel(@NonNull Application application, @NonNull TodoDao dao) {
        super(application);
        this.repository = new TodoRepository(dao);
        this.items = repository.observeAll();
    }

    public LiveData<List<TodoItem>> getItems() {
        return items;
    }

    public void add(@NonNull String title) {
        repository.add(title);
    }

    public void setDone(long id, boolean done) {
        repository.setDone(id, done);
    }

    public void rename(long id, @NonNull String title) {
        repository.rename(id, title);
    }

    public void delete(long id) {
        repository.delete(id);
    }

    @Override
    protected void onCleared() {
        super.onCleared();
        repository.shutdown();
    }
}
