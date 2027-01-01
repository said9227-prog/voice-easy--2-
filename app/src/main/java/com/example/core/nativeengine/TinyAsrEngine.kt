package com.example.core.nativeengine

import com.example.domain.model.PerformanceMode
import com.example.domain.model.TinyAsrEvent
import java.io.File
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors

sealed interface EngineAvailability {
    data class Ready(val apiVersion: Int, val pinnedBigCores: Int) : EngineAvailability
    data class Unavailable(val reason: String) : EngineAvailability
}

interface TinyAsrEngine {
    fun initialize(): EngineAvailability
    suspend fun loadModel(
        asrModelFile: File,
        vadModelFile: File,
        paraModelFile: File?,
        performanceMode: PerformanceMode,
    ): Result<List<String>>

    suspend fun startSession(langCode: String, performanceMode: PerformanceMode): Result<Unit>
    suspend fun acceptAudio(pcmFloat16k: FloatArray): Result<List<TinyAsrEvent>>
    suspend fun getFinalResult(): Result<List<TinyAsrEvent>>
    suspend fun stopSession()
    suspend fun release()
    suspend fun detectLanguage(
        lidModelFile: File,
        vadModelFile: File?,
        pcmFloat16k: FloatArray,
        candidateCodes: List<String>,
    ): Result<Pair<String, Float>>
}

/**
 * Real offline TinyASR engine wrapper.
 * Serializes all native calls onto a dedicated single-thread inference executor so
 * TinyASR sessions remain thread-safe and pinned to the device's fastest CPU cluster.
 */
class NativeTinyAsrEngine : TinyAsrEngine {

    private val executorLock = Any()
    @Volatile private var inferenceExecutor = createExecutor()
    @Volatile private var inferenceDispatcher = inferenceExecutor.asCoroutineDispatcher()

    private fun createExecutor() = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "VoiceEasy-TinyASR").apply { isDaemon = true }
    }

    private fun activeDispatcher() = synchronized(executorLock) {
        if (inferenceExecutor.isShutdown || inferenceExecutor.isTerminated) {
            inferenceExecutor = createExecutor()
            inferenceDispatcher = inferenceExecutor.asCoroutineDispatcher()
        }
        inferenceDispatcher
    }

    @Volatile private var modelHandle: Long = 0L
    @Volatile private var sessionHandle: Long = 0L
    @Volatile private var lidHandle: Long = 0L
    @Volatile private var loadedModelPath: String? = null
    @Volatile private var loadedLidPath: String? = null
    @Volatile private var pinnedBigCores: Int = 0
    @Volatile private var lastPartial: String = ""

    override fun initialize(): EngineAvailability {
        if (!TinyAsrJniBridge.isNativeLibraryLoaded) {
            return EngineAvailability.Unavailable(
                TinyAsrJniBridge.loadError
                    ?: "Native TinyASR library (libvoiceeasy_tinyasr.so) is not packaged in this APK build.",
            )
        }
        return try {
            val version = TinyAsrJniBridge.nativeVersion()
            EngineAvailability.Ready(apiVersion = version, pinnedBigCores = pinnedBigCores)
        } catch (t: Throwable) {
            EngineAvailability.Unavailable(t.message ?: "TinyASR native initialization failed.")
        }
    }

    override suspend fun loadModel(
        asrModelFile: File,
        vadModelFile: File,
        paraModelFile: File?,
        performanceMode: PerformanceMode,
    ): Result<List<String>> = withContext(activeDispatcher()) {
        if (!TinyAsrJniBridge.isNativeLibraryLoaded) {
            return@withContext Result.failure(
                IllegalStateException(
                    TinyAsrJniBridge.loadError
                        ?: "Native TinyASR library is not bundled in this build.",
                ),
            )
        }
        if (!asrModelFile.exists() || !vadModelFile.exists()) {
            return@withContext Result.failure(
                IllegalStateException("Required ASR or Silero VAD model file is missing."),
            )
        }

        try {
            if (pinnedBigCores == 0) {
                pinnedBigCores = TinyAsrJniBridge.nativePinBigCores()
            }

            if (modelHandle != 0L && loadedModelPath == asrModelFile.absolutePath) {
                TinyAsrJniBridge.nativeSetThreads(modelHandle, performanceMode.threads)
                val langs = TinyAsrJniBridge.nativeGetLanguages(modelHandle).toList()
                return@withContext Result.success(langs)
            }

            // Release previous session/model cleanly before loading a new pack
            if (sessionHandle != 0L) {
                TinyAsrJniBridge.nativeSessionFree(sessionHandle)
                sessionHandle = 0L
            }
            if (modelHandle != 0L) {
                TinyAsrJniBridge.nativeFreeModel(modelHandle)
                modelHandle = 0L
                loadedModelPath = null
            }

            val threads = if (pinnedBigCores > 0) {
                minOf(performanceMode.threads, pinnedBigCores)
            } else {
                performanceMode.threads
            }

            val handle = TinyAsrJniBridge.nativeLoadModel(
                asrPath = asrModelFile.absolutePath,
                vadPath = vadModelFile.absolutePath,
                paraPath = paraModelFile?.takeIf { it.exists() }?.absolutePath,
                threads = threads,
            )
            if (handle == 0L) {
                return@withContext Result.failure(IllegalStateException("TinyASR returned null model handle."))
            }
            modelHandle = handle
            loadedModelPath = asrModelFile.absolutePath
            val langs = TinyAsrJniBridge.nativeGetLanguages(handle).toList()
            Result.success(langs)
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    override suspend fun startSession(
        langCode: String,
        performanceMode: PerformanceMode,
    ): Result<Unit> = withContext(activeDispatcher()) {
        if (!TinyAsrJniBridge.isNativeLibraryLoaded) {
            return@withContext Result.failure(
                IllegalStateException("Native TinyASR library is not available."),
            )
        }
        val handle = modelHandle
        if (handle == 0L) {
            return@withContext Result.failure(IllegalStateException("No TinyASR model loaded."))
        }
        try {
            if (sessionHandle != 0L) {
                TinyAsrJniBridge.nativeSessionFree(sessionHandle)
                sessionHandle = 0L
            }
            lastPartial = ""
            val sHandle = TinyAsrJniBridge.nativeSessionNew(
                modelHandle = handle,
                lang = langCode,
                beam = performanceMode.beamWidth,
                lowCpu = if (performanceMode.lowCpu) 1 else 0,
            )
            if (sHandle == 0L) {
                return@withContext Result.failure(IllegalStateException("Failed to create TinyASR session."))
            }
            sessionHandle = sHandle
            Result.success(Unit)
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    override suspend fun acceptAudio(pcmFloat16k: FloatArray): Result<List<TinyAsrEvent>> =
        withContext(activeDispatcher()) {
            val sHandle = sessionHandle
            if (sHandle == 0L) {
                return@withContext Result.failure(IllegalStateException("No active TinyASR session."))
            }
            try {
                val json = TinyAsrJniBridge.nativeSessionPush(sHandle, pcmFloat16k, pcmFloat16k.size)
                val events = TinyAsrEventParser.parseEvents(json)
                events.lastOrNull { it.partialText.isNotEmpty() }?.let {
                    lastPartial = it.partialText
                }
                Result.success(events)
            } catch (t: Throwable) {
                Result.failure(t)
            }
        }

    override suspend fun getFinalResult(): Result<List<TinyAsrEvent>> =
        withContext(activeDispatcher()) {
            val sHandle = sessionHandle
            if (sHandle == 0L) {
                return@withContext Result.success(emptyList())
            }
            try {
                val json = TinyAsrJniBridge.nativeSessionFinish(sHandle)
                lastPartial = ""
                Result.success(TinyAsrEventParser.parseEvents(json))
            } catch (t: Throwable) {
                Result.failure(t)
            }
        }

    override suspend fun stopSession() = withContext(activeDispatcher()) {
        if (sessionHandle != 0L) {
            try {
                TinyAsrJniBridge.nativeSessionFree(sessionHandle)
            } catch (_: Throwable) {
            }
            sessionHandle = 0L
        }
        lastPartial = ""
    }

    override suspend fun detectLanguage(
        lidModelFile: File,
        vadModelFile: File?,
        pcmFloat16k: FloatArray,
        candidateCodes: List<String>,
    ): Result<Pair<String, Float>> = withContext(activeDispatcher()) {
        if (!TinyAsrJniBridge.isNativeLibraryLoaded) {
            return@withContext Result.failure(IllegalStateException("Native TinyASR library is not available."))
        }
        if (!lidModelFile.exists()) {
            return@withContext Result.failure(IllegalStateException("TinyLID model file is not downloaded."))
        }
        try {
            if (lidHandle == 0L || loadedLidPath != lidModelFile.absolutePath) {
                if (lidHandle != 0L) {
                    TinyAsrJniBridge.nativeLidFree(lidHandle)
                    lidHandle = 0L
                }
                val h = TinyAsrJniBridge.nativeLidLoad(
                    lidPath = lidModelFile.absolutePath,
                    vadPath = vadModelFile?.takeIf { it.exists() }?.absolutePath,
                    threads = 2,
                )
                if (h == 0L) {
                    return@withContext Result.failure(IllegalStateException("Failed to load TinyLID model."))
                }
                lidHandle = h
                loadedLidPath = lidModelFile.absolutePath
            }
            val csv = candidateCodes.joinToString(",")
            val raw = TinyAsrJniBridge.nativeLidDetect(lidHandle, pcmFloat16k, pcmFloat16k.size, csv)
                ?: return@withContext Result.failure(IllegalStateException("No speech detected for language identification."))
            val parts = raw.split(":")
            val code = parts.getOrNull(0).orEmpty()
            val prob = parts.getOrNull(1)?.toFloatOrNull() ?: 0f
            Result.success(code to prob)
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    override suspend fun release() = withContext(activeDispatcher()) {
        if (sessionHandle != 0L) {
            try {
                TinyAsrJniBridge.nativeSessionFree(sessionHandle)
            } catch (_: Throwable) {
            }
            sessionHandle = 0L
        }
        if (modelHandle != 0L) {
            try {
                TinyAsrJniBridge.nativeFreeModel(modelHandle)
            } catch (_: Throwable) {
            }
            modelHandle = 0L
            loadedModelPath = null
        }
        if (lidHandle != 0L) {
            try {
                TinyAsrJniBridge.nativeLidFree(lidHandle)
            } catch (_: Throwable) {
            }
            lidHandle = 0L
            loadedLidPath = null
        }
    }

    fun resetSessionAsync() {
        synchronized(executorLock) {
            if (inferenceExecutor.isShutdown || inferenceExecutor.isTerminated) return
            inferenceExecutor.execute {
                if (sessionHandle != 0L) {
                    try {
                        TinyAsrJniBridge.nativeSessionFree(sessionHandle)
                    } catch (_: Throwable) {
                    }
                    sessionHandle = 0L
                }
                lastPartial = ""
            }
        }
    }

    fun shutdown() {
        synchronized(executorLock) {
            inferenceExecutor.shutdownNow()
        }
    }
}
