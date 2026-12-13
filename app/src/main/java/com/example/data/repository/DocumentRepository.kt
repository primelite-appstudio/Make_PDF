package com.example.data.repository

import com.example.data.local.DocumentDao
import com.example.data.local.ShortenedUrlDao
import com.example.data.model.ConvertedDocument
import com.example.data.model.ShortenedUrlEntity
import kotlinx.coroutines.flow.Flow

class DocumentRepository(
    private val dao: DocumentDao,
    private val shortenedUrlDao: ShortenedUrlDao
) {
    val allDocuments: Flow<List<ConvertedDocument>> = dao.getAllDocuments()
    val favoriteDocuments: Flow<List<ConvertedDocument>> = dao.getFavoriteDocuments()
    val allShortenedUrls: Flow<List<ShortenedUrlEntity>> = shortenedUrlDao.getAllShortenedUrls()

    suspend fun getDocumentById(id: Long): ConvertedDocument? = dao.getDocumentById(id)

    suspend fun saveDocument(doc: ConvertedDocument): Long = dao.insertDocument(doc)

    suspend fun setFavorite(id: Long, isFavorite: Boolean) = dao.setFavorite(id, isFavorite)

    suspend fun deleteDocument(id: Long) = dao.deleteDocumentById(id)

    suspend fun clearHistory() = dao.clearAll()

    suspend fun saveShortenedUrl(item: ShortenedUrlEntity): Long =
        shortenedUrlDao.insertShortenedUrl(item)

    suspend fun deleteShortenedUrl(id: Long) = shortenedUrlDao.deleteShortenedUrlById(id)

    suspend fun clearShortenedUrls() = shortenedUrlDao.clearAll()
}
