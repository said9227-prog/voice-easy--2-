package com.example.data.repository

import com.example.data.local.CommandLogDao
import com.example.data.local.CommandLogEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class CommandLogRepository(private val dao: CommandLogDao) {

    val allLogs: Flow<List<CommandLogEntity>> = dao.observeAll()

    suspend fun log(
        rawUtterance: String,
        understoodAction: String,
        category: String,
        status: String,
        resultMessage: String,
    ): Long = withContext(Dispatchers.IO) {
        dao.insert(
            CommandLogEntity(
                rawUtterance = rawUtterance,
                understoodAction = understoodAction,
                category = category,
                status = status,
                resultMessage = resultMessage,
            ),
        )
    }

    suspend fun deleteById(id: Long) = withContext(Dispatchers.IO) {
        dao.deleteById(id)
    }

    suspend fun deleteAll() = withContext(Dispatchers.IO) {
        dao.deleteAll()
    }
}
