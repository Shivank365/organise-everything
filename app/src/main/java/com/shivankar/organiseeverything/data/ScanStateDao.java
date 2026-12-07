package com.shivankar.organiseeverything.data;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

@Dao
public interface ScanStateDao {

    @Query("SELECT * FROM scan_state WHERE id = " + ScanState.SINGLETON_ID)
    ScanState get();

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsert(ScanState state);

    @Query("DELETE FROM scan_state")
    void clear();
}
