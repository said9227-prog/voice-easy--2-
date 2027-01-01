package com.example.core.command

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.example.domain.model.AppLanguage

/**
 * Lifecycle-safe wrapper around Android's official [SpeechRecognizer] for instant,
 * high-accuracy floating voice commands.
 *
 * - Prefers on-device offline recognition on Android 12+ when available.
 * - Seamlessly falls back to the standard SpeechRecognizer if an on-device language pack
 *   is missing or unsupported.
 * - Requests up to 5 N-best hypotheses so [CommandParser.parseBest] can pick the exact
 *   matching command even for dialect phrasings (e.g. "إفتح الواتس اب", "افتح الكاميرا").
 * - Always executes recognizer calls on the Main Looper.
 */
class VoiceCommandRecognizer(
    private val context: Context,
    private val listener: Listener,
) {
    interface Listener {
        fun onReadyForSpeech()
        fun onRmsLevel(normalized: Float)
        fun onPartialResult(text: String)
        fun onResults(candidates: List<String>)
        fun onError(errorCode: Int, messageAr: String, messageEn: String)
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var usingOnDevice: Boolean = false
    private var didFallbackToDefault: Boolean = false
    private var activeSessionId: Int = 0
    private var currentLanguage: AppLanguage = AppLanguage.ARABIC
    private var lastPartialText: String = ""

    fun startListening(language: AppLanguage) {
        runOnMain {
            currentLanguage = language
            didFallbackToDefault = false
            lastPartialText = ""
            startInternal(preferOnDevice = true)
        }
    }

    fun stopListening() {
        runOnMain {
            try {
                recognizer?.stopListening()
            } catch (_: Exception) {
            }
        }
    }

    fun cancel() {
        runOnMain {
            activeSessionId++
            try {
                recognizer?.cancel()
            } catch (_: Exception) {
            }
        }
    }

    fun destroy() {
        runOnMain {
            activeSessionId++
            destroyRecognizerOnly()
        }
    }

    private fun startInternal(preferOnDevice: Boolean) {
        destroyRecognizerOnly()
        val sessionId = ++activeSessionId

        val canUseOnDevice = preferOnDevice &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(context) }.getOrDefault(false)

        val created = try {
            if (canUseOnDevice && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                usingOnDevice = true
                SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            } else {
                usingOnDevice = false
                if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                    listener.onError(
                        SpeechRecognizer.ERROR_CLIENT,
                        "لا يوجد محرك تعرف صوتي متاح على هذا الجهاز.",
                        "No speech recognition service available on this device.",
                    )
                    return
                }
                SpeechRecognizer.createSpeechRecognizer(context)
            }
        } catch (_: Exception) {
            if (canUseOnDevice && !didFallbackToDefault) {
                didFallbackToDefault = true
                startInternal(preferOnDevice = false)
                return
            }
            listener.onError(
                SpeechRecognizer.ERROR_CLIENT,
                "تعذر تشغيل الميكروفون للتعرف الصوتي.",
                "Failed to initialize speech recognizer.",
            )
            return
        }

        recognizer = created
        created.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                if (sessionId != activeSessionId) return
                listener.onReadyForSpeech()
            }

            override fun onBeginningOfSpeech() = Unit

            override fun onRmsChanged(rmsdB: Float) {
                if (sessionId != activeSessionId) return
                // SpeechRecognizer rmsdB typically ranges from ~ -2 dB (silence) to ~ 10 dB (loud)
                val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                listener.onRmsLevel(normalized)
            }

            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() = Unit

            override fun onError(error: Int) {
                if (sessionId != activeSessionId) return

                // Automatic single fallback from on-device to standard recognizer when pack missing
                val canFallback = usingOnDevice && !didFallbackToDefault && (
                    error == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED ||
                        error == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ||
                        error == 13 || // ERROR_LANGUAGE_UNAVAILABLE (API 31)
                        error == 12 || // ERROR_LANGUAGE_NOT_SUPPORTED (API 31)
                        error == SpeechRecognizer.ERROR_CANNOT_CHECK_SUPPORT ||
                        error == SpeechRecognizer.ERROR_CLIENT
                    )
                if (canFallback) {
                    didFallbackToDefault = true
                    startInternal(preferOnDevice = false)
                    return
                }

                // If recognizer timed out after already capturing clear partial speech, use it!
                if ((error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) &&
                    lastPartialText.isNotBlank()
                ) {
                    val candidate = lastPartialText.trim()
                    lastPartialText = ""
                    listener.onResults(listOf(candidate))
                    return
                }

                val (msgAr, msgEn) = mapError(error)
                listener.onError(error, msgAr, msgEn)
            }

            override fun onResults(results: Bundle?) {
                if (sessionId != activeSessionId) return
                val matches = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.map { it.trim() }
                    ?.filter { it.isNotEmpty() }
                    .orEmpty()

                val finalCandidates = when {
                    matches.isNotEmpty() -> matches
                    lastPartialText.isNotBlank() -> listOf(lastPartialText.trim())
                    else -> emptyList()
                }
                lastPartialText = ""

                if (finalCandidates.isEmpty()) {
                    listener.onError(
                        SpeechRecognizer.ERROR_NO_MATCH,
                        "لم أفهم الكلام، اضغط وتحدث بوضوح.",
                        "Didn't catch that. Tap and speak clearly.",
                    )
                } else {
                    listener.onResults(finalCandidates)
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                if (sessionId != activeSessionId) return
                val partial = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                    .orEmpty()
                if (partial.isNotEmpty()) {
                    lastPartialText = partial
                    listener.onPartialResult(partial)
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })

        val langTag = if (currentLanguage == AppLanguage.ARABIC) "ar-SA" else "en-US"
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, langTag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, langTag)
            putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1200L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 900L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 400L)
        }

        try {
            created.startListening(intent)
        } catch (_: Exception) {
            if (usingOnDevice && !didFallbackToDefault) {
                didFallbackToDefault = true
                startInternal(preferOnDevice = false)
            } else {
                listener.onError(
                    SpeechRecognizer.ERROR_CLIENT,
                    "تعذر بدء الاستماع الصوتي.",
                    "Could not start listening.",
                )
            }
        }
    }

    private fun destroyRecognizerOnly() {
        val current = recognizer
        recognizer = null
        try {
            current?.cancel()
            current?.destroy()
        } catch (_: Exception) {
        }
    }

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    companion object {
        fun mapError(code: Int): Pair<String, String> = when (code) {
            SpeechRecognizer.ERROR_AUDIO ->
                "تعذر التقاط الصوت من الميكروفون." to "Microphone audio capture error."
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                "يرجى منح إذن الميكروفون أولاً." to "Please grant microphone permission first."
            SpeechRecognizer.ERROR_NO_MATCH ->
                "لم أسمع أمراً واضحاً، حاول مجدداً." to "Didn't catch a clear command. Try again."
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                "لم يتم رصد صوت. اضغط وتحدث." to "No speech detected. Tap and speak."
            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                "الحزمة الصوتية غير متاحة دون إنترنت." to "Offline speech pack unavailable without network."
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY ->
                "محرك الصوت مشغول، انتظر لحظة." to "Speech recognizer is busy."
            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
            SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE,
            -> "اللغة المطلوبة غير مدعومة حالياً في محرك الصوت." to "Selected language pack is unavailable."
            else ->
                "تعذر التعرف على الصوت (رمز $code)." to "Speech recognition failed (code $code)."
        }
    }
}
