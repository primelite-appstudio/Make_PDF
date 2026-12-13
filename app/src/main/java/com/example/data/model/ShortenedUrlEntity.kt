package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "shortened_urls")
data class ShortenedUrlEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val originalUrl: String,
    val shortUrl: String,
    val timestamp: Long = System.currentTimeMillis()
)
