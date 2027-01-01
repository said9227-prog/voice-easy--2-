package com.example.data.repository

import com.example.data.local.TranscriptionDao
import com.example.data.local.TranscriptionEntity
import com.example.domain.model.SortOrder
import com.example.domain.model.TranscriptionItem
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class TranscriptionRepository(private val dao: TranscriptionDao) {

    fun observeAll(sortOrder: SortOrder): Flow<List<TranscriptionItem>> {
        val source = when (sortOrder) {
            SortOrder.NEWEST -> dao.observeAllNewest()
            SortOrder.OLDEST -> dao.observeAllOldest()
        }
        return source.map { list -> list.map { it.toDomain() } }
    }

    suspend fun getById(id: Long): TranscriptionItem? = withContext(Dispatchers.IO) {
        dao.getById(id)?.toDomain()
    }

    suspend fun save(item: TranscriptionItem): Long = withContext(Dispatchers.IO) {
        dao.insert(TranscriptionEntity.fromDomain(item))
    }

    suspend fun update(item: TranscriptionItem) = withContext(Dispatchers.IO) {
        dao.update(
            TranscriptionEntity.fromDomain(
                item.copy(updatedAt = System.currentTimeMillis()),
            ),
        )
    }

    suspend fun delete(item: TranscriptionItem, deleteAudioFile: Boolean = true) =
        withContext(Dispatchers.IO) {
            if (deleteAudioFile && !item.audioFilePath.isNullOrBlank()) {
                try {
                    File(item.audioFilePath).delete()
                } catch (_: Exception) {
                }
            }
            dao.deleteById(item.id)
        }

    suspend fun deleteAll() = withContext(Dispatchers.IO) {
        val audioPaths = dao.getAllAudioPaths()
        audioPaths.forEach { path ->
            try {
                File(path).delete()
            } catch (_: Exception) {
            }
        }
        dao.deleteAll()
    }
}
