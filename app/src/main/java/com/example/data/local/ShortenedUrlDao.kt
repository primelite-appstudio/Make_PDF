package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.model.ShortenedUrlEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ShortenedUrlDao {
    @Query("SELECT * FROM shortened_urls ORDER BY timestamp DESC")
    fun getAllShortenedUrls(): Flow<List<ShortenedUrlEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertShortenedUrl(item: ShortenedUrlEntity): Long

    @Query("DELETE FROM shortened_urls WHERE id = :id")
    suspend fun deleteShortenedUrlById(id: Long)

    @Query("DELETE FROM shortened_urls")
    suspend fun clearAll()
}
