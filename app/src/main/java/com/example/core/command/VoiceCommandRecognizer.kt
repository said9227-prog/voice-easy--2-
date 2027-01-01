package com.example.core.command

import android.content.Context
import android.speech.SpeechRecognizer
import com.example.VoiceEasyApp
import com.example.core.model.ModelCatalog
import com.example.core.nativeengine.EngineAvailability
import com.example.core.nativeengine.TinyAsrEventParser
import com.example.domain.model.AppLanguage
import com.example.domain.model.TinyAsrEvent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Floating-command adapter backed by the exact same offline Telegram TinyASR engine,
 * model manager and 16 kHz AudioRecorderManager used by the main dictation screen.
 *
 * No Android SpeechRecognizer / Google language pack is involved in this path.
 * The shared engine serializes JNI calls on its dedicated inference thread.
 */
class VoiceCommandRecognizer(
    context: Context,
    private val listener: Listener,
) {
    interface Listener {
        fun onReadyForSpeech()
        fun onRmsLevel(normalized: Float)
        fun onPartialResult(text: String)
        fun onResults(candidates: List<String>)
        fun onError(errorCode: Int, messageAr: String, messageEn: String)
    }

    private val app = context.applicationContext as VoiceEasyApp
    private val container = app.container
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @Volatile private var active = false
    @Volatile private var destroyed = false
    private var operationJob: Job? = null
    private var consumerJob: Job? = null
    private var committedText = ""
    private var partialText = ""
    private var selectedLanguage = AppLanguage.ARABIC

    fun startListening(language: AppLanguage) {
        if (destroyed || active || operationJob?.isActive == true) return
        selectedLanguage = language
        operationJob = scope.launch {
            try {
                // Do not steal the microphone or replace a live dictation session.
                if (container.audioRecorder.isRecording) {
                    reportError(SpeechRecognizer.ERROR_RECOGNIZER_BUSY, "أوقف التسجيل الرئيسي أولاً ثم استخدم المساعد العائم.", "Stop the main dictation before using the floating assistant.")
                    return@launch
                }

                val prefs = container.preferencesRepository.preferences.first()
                val langCode = prefs.recognitionLanguage.trim().lowercase()
                    .ifBlank { if (language == AppLanguage.ARABIC) "ar" else "en" }
                val modelSpec = ModelCatalog.findModelForLanguage(langCode)
                if (modelSpec == null) {
                    reportError(SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, "لا توجد حزمة TinyASR للغة المحددة ($langCode).", "No TinyASR model is available for the selected language ($langCode).")
                    return@launch
                }

                val availability = container.tinyAsrEngine.initialize()
                if (availability is EngineAvailability.Unavailable) {
                    reportError(SpeechRecognizer.ERROR_CLIENT, availability.reason, availability.reason)
                    return@launch
                }
                val vadSpec = ModelCatalog.sileroVad
                if (!container.modelManager.isInstalled(modelSpec) || !container.modelManager.isInstalled(vadSpec)) {
                    reportError(SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE, "حمّل نموذج اللغة وSilero VAD من صفحة النماذج أولاً.", "Download the selected language model and Silero VAD first.")
                    return@launch
                }

                val paraFile = container.modelManager.getUnpackedFile(ModelCatalog.tinyPar)
                    .takeIf { it.exists() }
                val loaded = withTimeoutOrNull(20_000L) {
                    container.tinyAsrEngine.loadModel(
                        asrModelFile = container.modelManager.getUnpackedFile(modelSpec),
                        vadModelFile = container.modelManager.getUnpackedFile(vadSpec),
                        paraModelFile = paraFile,
                        performanceMode = prefs.performanceMode,
                    )
                } ?: Result.failure(IllegalStateException("Timed out loading TinyASR model."))
                val availableLanguages = loaded.getOrElse {
                    reportError(SpeechRecognizer.ERROR_CLIENT, it.message ?: "تعذر تحميل نموذج TinyASR.", it.message ?: "Failed to load TinyASR model.")
                    return@launch
                }
                val normalizedAvailable = availableLanguages.map { it.replace('_', '-').lowercase() }
                if (normalizedAvailable.none { it == langCode.replace('_', '-').lowercase() }) {
                    reportError(SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, "النموذج المحمّل لا يحتوي على اللغة $langCode.", "The loaded model does not contain language $langCode.")
                    return@launch
                }

                val session = withTimeoutOrNull(8_000L) {
                    container.tinyAsrEngine.startSession(langCode, prefs.performanceMode)
                } ?: Result.failure(IllegalStateException("Timed out starting TinyASR session."))
                session.getOrElse {
                    reportError(SpeechRecognizer.ERROR_CLIENT, it.message ?: "تعذر بدء جلسة TinyASR.", it.message ?: "Failed to start TinyASR session.")
                    return@launch
                }

                committedText = ""
                partialText = ""
                var recorderError: String? = null
                container.audioRecorder.start(
                    scope = scope,
                    saveWavFile = false,
                    onFocusLost = { stopListening() },
                    onError = { message ->
                        recorderError = message
                        scope.launch {
                            if (active) reportError(SpeechRecognizer.ERROR_AUDIO, message, message)
                        }
                    },
                )
                if (!container.audioRecorder.isRecording) {
                    container.tinyAsrEngine.stopSession()
                    reportError(SpeechRecognizer.ERROR_AUDIO, recorderError ?: "تعذر تشغيل الميكروفون.", recorderError ?: "Could not start microphone.")
                    return@launch
                }

                active = true
                listener.onReadyForSpeech()
                consumerJob?.cancel()
                consumerJob = scope.launch {
                    for (frame in container.audioRecorder.audioFrames) {
                        // Drain buffered frames after stop so session_finish receives the full queue.
                        listener.onRmsLevel(container.audioRecorder.amplitude.value)
                        val result = container.tinyAsrEngine.acceptAudio(frame)
                        result.onSuccess(::consumeEvents).onFailure {
                            if (active) reportError(SpeechRecognizer.ERROR_CLIENT, it.message ?: "خطأ في استدلال TinyASR.", it.message ?: "TinyASR inference error.")
                        }
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                if (!destroyed) reportError(SpeechRecognizer.ERROR_CLIENT, error.message ?: "حدث خطأ أثناء تشغيل TinyASR.", error.message ?: "TinyASR startup failed.")
            }
        }
    }

    fun stopListening() {
        if (!active) return
        active = false
        scope.launch {
            try {
                container.audioRecorder.stop()
                val consumer = consumerJob
                consumerJob = null
                if (consumer != null) {
                    val joined = withTimeoutOrNull(2_500L) { consumer.join(); true } ?: false
                    if (!joined) consumer.cancel()
                }
                val finalEvents = withTimeoutOrNull(5_000L) { container.tinyAsrEngine.getFinalResult() }
                finalEvents?.onSuccess(::consumeEvents)
                container.tinyAsrEngine.stopSession()
                val finalText = (committedText + if (partialText.isNotBlank()) " $partialText" else "").trim()
                if (finalText.isBlank()) {
                    reportError(SpeechRecognizer.ERROR_NO_MATCH, "لم أسمع أمراً واضحاً. اضغط وتحدث مجدداً.", "No clear command was recognized. Tap and try again.")
                } else {
                    listener.onResults(listOf(finalText))
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                container.tinyAsrEngine.stopSession()
                reportError(SpeechRecognizer.ERROR_CLIENT, error.message ?: "تعذر إنهاء التعرف الصوتي.", error.message ?: "Failed to finish recognition.")
            }
        }
    }

    fun cancel() {
        active = false
        operationJob?.cancel()
        consumerJob?.cancel()
        consumerJob = null
        container.audioRecorder.cancel()
        scope.launch { container.tinyAsrEngine.stopSession() }
    }

    fun destroy() {
        if (destroyed) return
        destroyed = true
        active = false
        operationJob?.cancel()
        consumerJob?.cancel()
        consumerJob = null
        container.audioRecorder.cancel()
        scope.launch {
            try {
                container.tinyAsrEngine.stopSession()
            } finally {
                scope.cancel()
            }
        }
    }

    private fun consumeEvents(events: List<TinyAsrEvent>) {
        if (events.isEmpty()) return
        for (event in events) {
            if (event.replacedText != null) {
                committedText = event.replacedText
                partialText = ""
            } else {
                for (word in event.committedWords) {
                    committedText = TinyAsrEventParser.appendCommittedChunk(committedText, word)
                }
                if (event.committedWords.isNotEmpty() && event.partialText.isEmpty()) partialText = ""
            }
            if (event.partialText.isNotEmpty()) partialText = event.partialText
        }
        val visible = (committedText + if (partialText.isNotBlank()) " $partialText" else "").trim()
        if (visible.isNotEmpty()) listener.onPartialResult(visible)
    }

    private fun reportError(code: Int, arabic: String, english: String) {
        active = false
        runCatching { container.audioRecorder.stop() }
        scope.launch { runCatching { container.tinyAsrEngine.stopSession() } }
        listener.onError(code, arabic, english)
    }

    companion object {
        fun mapError(code: Int): Pair<String, String> = when (code) {
            SpeechRecognizer.ERROR_AUDIO ->
                "تعذر التقاط الصوت من الميكروفون." to "Microphone audio capture error."
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                "يرجى منح إذن الميكروفون أولاً." to "Please grant microphone permission first."
            SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                "لم أسمع أمراً واضحاً، حاول مجدداً." to "Didn't catch a clear command. Try again."
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY ->
                "محرك الصوت مشغول، أوقف التسجيل الحالي أولاً." to "The audio engine is busy. Stop the current recording first."
            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
            SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
                "اللغة المحددة غير موجودة في نموذج TinyASR المثبت." to "The selected language is not present in the installed TinyASR model."
            else ->
                "تعذر التعرف على الصوت (رمز $code)." to "Speech recognition failed (code $code)."
        }
    }
}
