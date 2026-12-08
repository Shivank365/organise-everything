package com.shivankar.organiseeverything.data;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import java.util.List;

@Dao
public interface MyAccountDao {

    @Query("SELECT * FROM my_accounts ORDER BY card, maskDigits")
    List<MyAccount> getAllOnce();

    @Query("SELECT * FROM my_accounts ORDER BY card, maskDigits")
    LiveData<List<MyAccount>> observeAll();

    @Query("SELECT COUNT(*) FROM my_accounts")
    int count();

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsert(MyAccount account);

    @Query("DELETE FROM my_accounts WHERE maskDigits = :maskDigits")
    void deleteByMask(String maskDigits);

    @Query("DELETE FROM my_accounts")
    void deleteAll();
}
