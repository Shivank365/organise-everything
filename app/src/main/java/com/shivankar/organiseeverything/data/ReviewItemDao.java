package com.shivankar.organiseeverything.data;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import java.util.List;

@Dao
public interface ReviewItemDao {

    @Query("SELECT * FROM review_items WHERE resolved = 0 ORDER BY receivedAt DESC, id DESC")
    LiveData<List<ReviewItem>> observeUnresolved();

    @Query("SELECT * FROM review_items ORDER BY receivedAt DESC, id DESC")
    List<ReviewItem> getAllOnce();

    @Query("SELECT COUNT(*) FROM review_items WHERE resolved = 0")
    int unresolvedCount();

    @Query("SELECT COUNT(*) FROM review_items WHERE resolved = 0")
    LiveData<Integer> observeUnresolvedCount();

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    long insertIgnoringDuplicate(ReviewItem item);

    @Query("UPDATE review_items SET resolved = 1 WHERE id = :id")
    void markResolved(long id);

    @Query("DELETE FROM review_items")
    void deleteAll();
}
