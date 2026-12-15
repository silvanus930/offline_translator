package com.translator.data;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;

import java.util.List;

@Dao
public interface TranslationDao {
    @Insert
    long insert(Translation translation);

    @Query("SELECT * FROM translations ORDER BY createdAt DESC")
    LiveData<List<Translation>> observeAll();

    @Query("SELECT * FROM translations ORDER BY createdAt DESC")
    List<Translation> getAllSync();

    @Query("DELETE FROM translations")
    void clearAll();

    @Query("DELETE FROM translations WHERE id = :id")
    void deleteById(long id);
}
