package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.domain.model.TranscriptionItem

@Entity(tableName = "transcriptions")
data class TranscriptionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val text: String,
    val languageCode: String,
    val modelId: String,
    val durationMs: Long,
    val audioFilePath: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
) {
    fun toDomain(): TranscriptionItem = TranscriptionItem(
        id = id,
        title = title,
        text = text,
        languageCode = languageCode,
        modelId = modelId,
        durationMs = durationMs,
        audioFilePath = audioFilePath,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )

    companion object {
        fun fromDomain(item: TranscriptionItem): TranscriptionEntity = TranscriptionEntity(
            id = item.id,
            title = item.title,
            text = item.text,
            languageCode = item.languageCode,
            modelId = item.modelId,
            durationMs = item.durationMs,
            audioFilePath = item.audioFilePath,
            createdAt = item.createdAt,
            updatedAt = item.updatedAt,
        )
    }
}
