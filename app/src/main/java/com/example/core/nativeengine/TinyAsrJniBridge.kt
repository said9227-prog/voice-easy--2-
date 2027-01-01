package com.example.core.nativeengine

/**
 * Low-level JNI declarations bound to native/jni/tinyasr_jni.c.
 *
 * Only invoked after checking [isNativeLibraryLoaded]. Never emits mock results when
 * the native shared library (`libvoiceeasy_tinyasr.so`) is not packaged in the APK.
 */
object TinyAsrJniBridge {

    @Volatile
    var isNativeLibraryLoaded: Boolean = false
        private set

    @Volatile
    var loadError: String? = null
        private set

    init {
        try {
            System.loadLibrary("voiceeasy_tinyasr")
            isNativeLibraryLoaded = true
            loadError = null
        } catch (t: UnsatisfiedLinkError) {
            isNativeLibraryLoaded = false
            loadError = t.message ?: "libvoiceeasy_tinyasr.so is not bundled in this build."
        } catch (t: SecurityException) {
            isNativeLibraryLoaded = false
            loadError = t.message ?: "Security error loading libvoiceeasy_tinyasr.so."
        }
    }

    @JvmStatic external fun nativeVersion(): Int

    @JvmStatic external fun nativePinBigCores(): Int

    @JvmStatic external fun nativeLoadModel(
        asrPath: String,
        vadPath: String,
        paraPath: String?,
        threads: Int,
    ): Long

    @JvmStatic external fun nativeFreeModel(modelHandle: Long)

    @JvmStatic external fun nativeChunkMs(modelHandle: Long): Int

    @JvmStatic external fun nativeGetLanguages(modelHandle: Long): Array<String>

    @JvmStatic external fun nativeSetThreads(modelHandle: Long, threads: Int)

    @JvmStatic external fun nativeSessionNew(
        modelHandle: Long,
        lang: String,
        beam: Int,
        lowCpu: Int,
    ): Long

    @JvmStatic external fun nativeSessionPush(
        sessionHandle: Long,
        pcm: FloatArray,
        length: Int,
    ): String

    @JvmStatic external fun nativeSessionFinish(sessionHandle: Long): String

    @JvmStatic external fun nativeSessionFree(sessionHandle: Long)

    @JvmStatic external fun nativeLidLoad(
        lidPath: String,
        vadPath: String?,
        threads: Int,
    ): Long

    @JvmStatic external fun nativeLidDetect(
        lidHandle: Long,
        pcm: FloatArray,
        length: Int,
        candidates: String?,
    ): String?

    @JvmStatic external fun nativeLidFree(lidHandle: Long)
}
