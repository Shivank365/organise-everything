package com.shivankar.organiseeverything.data;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;

import java.util.List;

/**
 * Open items first, newest first within each group.
 *
 * <p>The synchronous variants exist for the DAO tests: LiveData would need an
 * observer and a main looper to deliver anything.
 */
@Dao
public interface TodoDao {

    @Query("SELECT * FROM todo_items ORDER BY done ASC, createdAt DESC")
    LiveData<List<TodoItem>> observeAll();

    @Query("SELECT * FROM todo_items ORDER BY done ASC, createdAt DESC")
    List<TodoItem> getAllOnce();

    @Query("SELECT * FROM todo_items WHERE id = :id")
    TodoItem findById(long id);

    @Insert
    long insert(TodoItem item);

    @Query("UPDATE todo_items SET done = :done WHERE id = :id")
    void setDone(long id, boolean done);

    @Query("UPDATE todo_items SET title = :title WHERE id = :id")
    void rename(long id, String title);

    @Query("DELETE FROM todo_items WHERE id = :id")
    void deleteById(long id);

    /**
     * Removes items by exact title, which is how demo to-dos are taken out
     * again — they carry no marker column, and adding one to the schema for a
     * debug feature would be the wrong trade.
     */
    @Query("DELETE FROM todo_items WHERE title IN (:titles)")
    int deleteByTitleIn(List<String> titles);

    @Query("DELETE FROM todo_items")
    void deleteAll();
}
