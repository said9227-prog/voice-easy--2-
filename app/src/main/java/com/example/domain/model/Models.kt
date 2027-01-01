package com.example.domain.model

enum class AppLanguage(val code: String, val displayNameNative: String) {
    ARABIC("ar", "العربية"),
    ENGLISH("en", "English");

    companion object {
        fun fromCode(code: String): AppLanguage =
            entries.firstOrNull { it.code == code } ?: ARABIC
    }
}

enum class ThemeMode(val key: String) {
    LIGHT("light"),
    DARK("dark"),
    SYSTEM("system");

    companion object {
        fun fromKey(key: String): ThemeMode =
            entries.firstOrNull { it.key == key } ?: LIGHT
    }
}

/**
 * Directly maps to TinyASR C API parameters:
 * - threads -> tinyasr_set_threads(models, threads)
 * - beam -> tinyasr_session_new(..., beam, ...)
 * - lowCpu -> tinyasr_session_new(..., low_cpu, ...)
 */
enum class PerformanceMode(
    val key: String,
    val threads: Int,
    val beamWidth: Int,
    val lowCpu: Boolean,
) {
    BATTERY_SAVER("battery", threads = 1, beamWidth = 1, lowCpu = true),
    BALANCED("balanced", threads = 2, beamWidth = 2, lowCpu = false),
    PERFORMANCE("performance", threads = 4, beamWidth = 4, lowCpu = false);

    companion object {
        fun fromKey(key: String): PerformanceMode =
            entries.firstOrNull { it.key == key } ?: BALANCED
    }
}

enum class RecordingStatus {
    READY,
    RECORDING,
    PAUSED,
    PROCESSING,
    COMPLETED,
    ERROR,
}

enum class SortOrder {
    NEWEST,
    OLDEST,
}

data class TinyAsrModelSpec(
    val id: String,
    val fileName: String,
    val unpackedFileName: String,
    val displayNameEn: String,
    val displayNameAr: String,
    val languageCodes: List<String>,
    val primaryLangCode: String,
    val sizeBytes: Long,
    val sha256: String,
    val isAuxiliary: Boolean = false,
    val hfRevision: String = HF_MODEL_REVISION,
) {
    val downloadUrl: String
        get() = "https://huggingface.co/TelegramMessenger/TinyASR/resolve/$hfRevision/models/$fileName?download=true"

    companion object {
        const val HF_MODEL_REVISION = "0b8ad96c026b90e3d47e20fa2b3d7b0c87a68239"
        const val TINYASR_COMMIT = "c2e03f26442ab2e4b9e14c3919a85eede2f86d84"
    }
}

enum class ModelInstallState {
    NOT_DOWNLOADED,
    DOWNLOADING,
    PAUSED,
    VERIFYING,
    INSTALLED,
    FAILED,
}

data class ModelStatus(
    val spec: TinyAsrModelSpec,
    val installState: ModelInstallState = ModelInstallState.NOT_DOWNLOADED,
    val downloadedBytes: Long = 0L,
    val speedBytesPerSec: Long = 0L,
    val errorMessage: String? = null,
    val sha256Verified: Boolean = false,
) {
    val progress: Float
        get() = if (spec.sizeBytes > 0L) {
            (downloadedBytes.toFloat() / spec.sizeBytes.toFloat()).coerceIn(0f, 1f)
        } else 0f
}

data class TranscriptionItem(
    val id: Long = 0L,
    val title: String,
    val text: String,
    val languageCode: String,
    val modelId: String,
    val durationMs: Long,
    val audioFilePath: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

data class TinyAsrEvent(
    val committedWords: List<String> = emptyList(),
    val replacedText: String? = null,
    val partialText: String = "",
    val endOfUtterance: Boolean = false,
    val eouProbability: Float = 0f,
)
