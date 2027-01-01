package com.example.core.model

import android.content.Context
import android.os.StatFs
import com.example.domain.model.ModelInstallState
import com.example.domain.model.ModelStatus
import com.example.domain.model.TinyAsrModelSpec
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Manages offline TinyASR models inside app-private storage (no storage permissions required).
 * Supports HTTP Range pause/resume, cancellation, retry, available-space checks, SHA-256
 * verification against the pinned Hugging Face manifest, and safe gzip extraction to final paths.
 */
class ModelManager(private val context: Context) {

    private val modelsDir: File = File(context.filesDir, "tinyasr_models").apply { mkdirs() }
    private val tempDir: File = File(modelsDir, "tmp").apply { mkdirs() }

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val activeJobs = ConcurrentHashMap<String, Job>()

    private val _models = MutableStateFlow(
        ModelCatalog.allModels.associate { spec ->
            spec.id to initialStatusFor(spec)
        },
    )
    val models: StateFlow<Map<String, ModelStatus>> = _models.asStateFlow()

    fun getAvailableStorageBytes(): Long {
        return try {
            val stat = StatFs(modelsDir.path)
            stat.availableBlocksLong * stat.blockSizeLong
        } catch (_: Exception) {
            0L
        }
    }

    fun getUnpackedFile(spec: TinyAsrModelSpec): File = File(modelsDir, spec.unpackedFileName)

    fun getArchiveFile(spec: TinyAsrModelSpec): File = File(modelsDir, spec.fileName)

    fun getTempPartFile(spec: TinyAsrModelSpec): File = File(tempDir, "${spec.fileName}.part")

    fun getTempExtractFile(spec: TinyAsrModelSpec): File =
        File(tempDir, "${spec.unpackedFileName}.extracting")

    fun isInstalled(spec: TinyAsrModelSpec): Boolean {
        val unpacked = getUnpackedFile(spec)
        return unpacked.exists() && unpacked.length() > 0L
    }

    fun isReadyForLanguage(langCode: String): Boolean {
        val langSpec = ModelCatalog.findModelForLanguage(langCode) ?: return false
        return isInstalled(langSpec) && isInstalled(ModelCatalog.sileroVad)
    }

    fun refreshStatuses() {
        _models.value = ModelCatalog.allModels.associate { spec ->
            val current = _models.value[spec.id]
            if (current?.installState == ModelInstallState.DOWNLOADING ||
                current?.installState == ModelInstallState.VERIFYING
            ) {
                spec.id to current
            } else {
                spec.id to initialStatusFor(spec)
            }
        }
    }

    private fun initialStatusFor(spec: TinyAsrModelSpec): ModelStatus {
        val unpacked = getUnpackedFile(spec)
        if (unpacked.exists() && unpacked.length() > 0L) {
            val marker = File(modelsDir, "${spec.id}.verified")
            return ModelStatus(
                spec = spec,
                installState = ModelInstallState.INSTALLED,
                downloadedBytes = spec.sizeBytes,
                sha256Verified = marker.exists() && marker.readText().trim() == spec.sha256,
            )
        }
        val part = getTempPartFile(spec)
        if (part.exists() && part.length() > 0L) {
            return ModelStatus(
                spec = spec,
                installState = ModelInstallState.PAUSED,
                downloadedBytes = part.length(),
            )
        }
        return ModelStatus(spec = spec, installState = ModelInstallState.NOT_DOWNLOADED)
    }

    suspend fun downloadModel(
        spec: TinyAsrModelSpec,
        nativeVerifyCallback: ((File) -> Result<Unit>)? = null,
    ): Result<File> = withContext(Dispatchers.IO) {
        val existing = getUnpackedFile(spec)
        if (existing.exists() && existing.length() > 0L) {
            return@withContext Result.success(existing)
        }

        // Require at least 3x compressed size (gz + unpacked + margin)
        val requiredSpace = spec.sizeBytes * 3L + 16L * 1024L * 1024L
        val available = getAvailableStorageBytes()
        if (available > 0L && available < requiredSpace) {
            val msg = "Insufficient storage space. Need at least ${formatBytes(requiredSpace)}."
            updateStatus(spec.id) {
                it.copy(installState = ModelInstallState.FAILED, errorMessage = msg)
            }
            return@withContext Result.failure(IllegalStateException(msg))
        }

        val partFile = getTempPartFile(spec)
        val resumeOffset = if (partFile.exists()) partFile.length() else 0L

        updateStatus(spec.id) {
            it.copy(
                installState = ModelInstallState.DOWNLOADING,
                downloadedBytes = resumeOffset,
                errorMessage = null,
                speedBytesPerSec = 0L,
            )
        }

        try {
            val requestBuilder = Request.Builder().url(spec.downloadUrl)
            if (resumeOffset > 0L && resumeOffset < spec.sizeBytes) {
                requestBuilder.header("Range", "bytes=$resumeOffset-")
            }

            httpClient.newCall(requestBuilder.build()).execute().use { response ->
                if (!response.isSuccessful) {
                    val msg = "HTTP ${response.code}: ${response.message}"
                    updateStatus(spec.id) {
                        it.copy(installState = ModelInstallState.FAILED, errorMessage = msg)
                    }
                    return@withContext Result.failure(IllegalStateException(msg))
                }

                val body = response.body ?: run {
                    val msg = "Empty server response"
                    updateStatus(spec.id) {
                        it.copy(installState = ModelInstallState.FAILED, errorMessage = msg)
                    }
                    return@withContext Result.failure(IllegalStateException(msg))
                }

                val isResumed = response.code == 206 && resumeOffset > 0L
                val startBytes = if (isResumed) resumeOffset else 0L
                var totalRead = startBytes
                var windowStartTime = System.currentTimeMillis()
                var windowBytes = 0L
                val buffer = ByteArray(64 * 1024)

                FileOutputStream(partFile, isResumed).use { out ->
                    body.byteStream().use { input ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            out.write(buffer, 0, read)
                            totalRead += read
                            windowBytes += read

                            val now = System.currentTimeMillis()
                            val elapsed = now - windowStartTime
                            if (elapsed >= 250L) {
                                val speed = (windowBytes * 1000L) / elapsed
                                updateStatus(spec.id) {
                                    it.copy(
                                        installState = ModelInstallState.DOWNLOADING,
                                        downloadedBytes = totalRead,
                                        speedBytesPerSec = speed,
                                    )
                                }
                                windowStartTime = now
                                windowBytes = 0L
                            }
                        }
                    }
                }
            }

            updateStatus(spec.id) {
                it.copy(
                    installState = ModelInstallState.VERIFYING,
                    downloadedBytes = partFile.length(),
                    speedBytesPerSec = 0L,
                )
            }

            // 1. Verify exact SHA-256 of the downloaded .gz archive
            val actualHash = computeSha256(partFile)
            if (!actualHash.equals(spec.sha256, ignoreCase = true)) {
                partFile.delete()
                val msg = "Checksum mismatch (expected ${spec.sha256.take(10)}..., got ${actualHash.take(10)}...)."
                updateStatus(spec.id) {
                    it.copy(
                        installState = ModelInstallState.FAILED,
                        downloadedBytes = 0L,
                        errorMessage = msg,
                        sha256Verified = false,
                    )
                }
                return@withContext Result.failure(SecurityException(msg))
            }

            // 2. Verify gzip integrity & decompress atomically to a temporary file
            val tempExtract = getTempExtractFile(spec)
            try {
                decompressGzip(partFile, tempExtract)
            } catch (e: Exception) {
                tempExtract.delete()
                partFile.delete()
                val msg = "Corrupted compressed model archive: ${e.message}"
                updateStatus(spec.id) {
                    it.copy(
                        installState = ModelInstallState.FAILED,
                        downloadedBytes = 0L,
                        errorMessage = msg,
                    )
                }
                return@withContext Result.failure(e)
            }

            // 3. Optional native model load check before committing
            if (nativeVerifyCallback != null) {
                val verifyRes = nativeVerifyCallback(tempExtract)
                if (verifyRes.isFailure) {
                    tempExtract.delete()
                    val msg = "Native model validation failed: ${verifyRes.exceptionOrNull()?.message}"
                    updateStatus(spec.id) {
                        it.copy(installState = ModelInstallState.FAILED, errorMessage = msg)
                    }
                    return@withContext Result.failure(verifyRes.exceptionOrNull()!!)
                }
            }

            // 4. Atomically move into final app-private location
            val finalUnpacked = getUnpackedFile(spec)
            if (finalUnpacked.exists()) finalUnpacked.delete()
            if (!tempExtract.renameTo(finalUnpacked)) {
                tempExtract.copyTo(finalUnpacked, overwrite = true)
                tempExtract.delete()
            }
            partFile.delete()
            File(modelsDir, "${spec.id}.verified").writeText(spec.sha256)

            updateStatus(spec.id) {
                it.copy(
                    installState = ModelInstallState.INSTALLED,
                    downloadedBytes = spec.sizeBytes,
                    speedBytesPerSec = 0L,
                    errorMessage = null,
                    sha256Verified = true,
                )
            }
            Result.success(finalUnpacked)
        } catch (ce: CancellationException) {
            updateStatus(spec.id) {
                val len = if (partFile.exists()) partFile.length() else 0L
                it.copy(
                    installState = if (len > 0L) ModelInstallState.PAUSED else ModelInstallState.NOT_DOWNLOADED,
                    downloadedBytes = len,
                    speedBytesPerSec = 0L,
                )
            }
            throw ce
        } catch (e: Exception) {
            updateStatus(spec.id) {
                it.copy(
                    installState = ModelInstallState.FAILED,
                    downloadedBytes = if (partFile.exists()) partFile.length() else 0L,
                    speedBytesPerSec = 0L,
                    errorMessage = e.message ?: "Download failed",
                )
            }
            Result.failure(e)
        }
    }

    fun registerJob(modelId: String, job: Job) {
        activeJobs[modelId]?.cancel()
        activeJobs[modelId] = job
        job.invokeOnCompletion { activeJobs.remove(modelId, job) }
    }

    fun pauseDownload(spec: TinyAsrModelSpec) {
        activeJobs[spec.id]?.cancel()
        val len = getTempPartFile(spec).let { if (it.exists()) it.length() else 0L }
        updateStatus(spec.id) {
            it.copy(
                installState = if (len > 0L) ModelInstallState.PAUSED else ModelInstallState.NOT_DOWNLOADED,
                downloadedBytes = len,
                speedBytesPerSec = 0L,
            )
        }
    }

    fun cancelDownload(spec: TinyAsrModelSpec) {
        activeJobs[spec.id]?.cancel()
        getTempPartFile(spec).delete()
        getTempExtractFile(spec).delete()
        updateStatus(spec.id) {
            it.copy(
                installState = ModelInstallState.NOT_DOWNLOADED,
                downloadedBytes = 0L,
                speedBytesPerSec = 0L,
                errorMessage = null,
                sha256Verified = false,
            )
        }
    }

    fun deleteModel(spec: TinyAsrModelSpec) {
        activeJobs[spec.id]?.cancel()
        getUnpackedFile(spec).delete()
        getArchiveFile(spec).delete()
        getTempPartFile(spec).delete()
        getTempExtractFile(spec).delete()
        File(modelsDir, "${spec.id}.verified").delete()
        updateStatus(spec.id) {
            it.copy(
                installState = ModelInstallState.NOT_DOWNLOADED,
                downloadedBytes = 0L,
                speedBytesPerSec = 0L,
                errorMessage = null,
                sha256Verified = false,
            )
        }
    }

    fun deleteAllModels() {
        activeJobs.values.forEach { it.cancel() }
        activeJobs.clear()
        modelsDir.listFiles()?.forEach { it.deleteRecursively() }
        tempDir.mkdirs()
        refreshStatuses()
    }

    private fun updateStatus(modelId: String, transform: (ModelStatus) -> ModelStatus) {
        _models.update { current ->
            val old = current[modelId] ?: return@update current
            current + (modelId to transform(old))
        }
    }

    companion object {
        fun computeSha256(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            BufferedInputStream(FileInputStream(file), 64 * 1024).use { input ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buf)
                    if (read == -1) break
                    digest.update(buf, 0, read)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }

        fun decompressGzip(source: File, target: File) {
            GZIPInputStream(BufferedInputStream(FileInputStream(source), 64 * 1024)).use { gz ->
                BufferedOutputStream(FileOutputStream(target), 64 * 1024).use { out ->
                    val buf = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val read = gz.read(buf)
                        if (read == -1) break
                        out.write(buf, 0, read)
                        total += read
                    }
                    if (total == 0L) {
                        throw IllegalStateException("Decompressed file is empty")
                    }
                }
            }
        }

        fun formatBytes(bytes: Long): String {
            if (bytes < 1024L) return "$bytes B"
            val kb = bytes / 1024.0
            if (kb < 1024.0) return "%.1f KB".format(kb)
            val mb = kb / 1024.0
            if (mb < 1024.0) return "%.1f MB".format(mb)
            return "%.2f GB".format(mb / 1024.0)
        }
    }
}
