package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "command_logs")
data class CommandLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val rawUtterance: String,
    val understoodAction: String,
    val category: String,
    val status: String,
    val resultMessage: String,
    val timestamp: Long = System.currentTimeMillis(),
)
