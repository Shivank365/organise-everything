package com.shivankar.organiseeverything.data;

import androidx.annotation.Nullable;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

@Dao
public interface AppSettingDao {

    @Query("SELECT value FROM app_settings WHERE key = :key")
    @Nullable
    String value(String key);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsert(AppSetting setting);

    @Query("DELETE FROM app_settings WHERE key = :key")
    void delete(String key);
}
