package com.shivankar.organiseeverything.data;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import java.util.List;

@Dao
public interface KnownSenderDao {

    @Query("SELECT * FROM known_senders ORDER BY entityCode ASC")
    List<KnownSender> getAllOnce();

    @Query("SELECT * FROM known_senders ORDER BY entityCode ASC")
    LiveData<List<KnownSender>> observeAll();

    @Query("SELECT entityCode FROM known_senders WHERE transactional = 1")
    List<String> transactionalCodes();

    @Query("SELECT * FROM known_senders WHERE transactional = 1")
    List<KnownSender> transactionalSenders();

    @Query("SELECT * FROM known_senders WHERE entityCode = :entityCode")
    KnownSender findByCode(String entityCode);

    @Query("SELECT COUNT(*) FROM known_senders")
    int count();

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsert(KnownSender sender);

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    void insertAllIgnoringExisting(List<KnownSender> senders);

    @Query("DELETE FROM known_senders WHERE entityCode = :entityCode")
    void deleteByCode(String entityCode);
}
