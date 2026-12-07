package com.shivankar.organiseeverything.data;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import java.util.List;

@Dao
public interface ExpenseDao {

    @Query("SELECT * FROM expenses ORDER BY occurredAt DESC, id DESC")
    LiveData<List<Expense>> observeAll();

    @Query("SELECT * FROM expenses ORDER BY occurredAt DESC, id DESC")
    List<Expense> getAllOnce();

    @Query("SELECT * FROM expenses WHERE dedupeKey = :key")
    Expense findByKey(String key);

    @Query("SELECT COUNT(*) FROM expenses")
    int count();

    /**
     * @return the new row id, or -1 when the unique index rejected it as a
     *         message already seen. The caller counts duplicates from this.
     */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    long insertIgnoringDuplicate(Expense expense);

    @Query("DELETE FROM expenses")
    void deleteAll();
}
