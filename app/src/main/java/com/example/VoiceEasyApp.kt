package com.example

import android.app.Application
import android.speech.tts.TextToSpeech
import com.example.core.audio.AudioRecorderManager
import com.example.core.command.CommandExecutor
import com.example.core.model.ModelManager
import com.example.core.nativeengine.NativeTinyAsrEngine
import com.example.data.local.VoiceEasyDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.CommandLogRepository
import com.example.data.repository.TranscriptionRepository
import com.example.domain.model.AppLanguage
import com.example.service.FloatingAssistantService
import java.util.Locale
import kotlinx.coroutines.flow.MutableSharedFlow

class VoiceEasyContainer(private val application: Application) {
    val database: VoiceEasyDatabase by lazy { VoiceEasyDatabase.getInstance(application) }
    val transcriptionRepository: TranscriptionRepository by lazy {
        TranscriptionRepository(database.transcriptionDao())
    }
    val commandLogRepository: CommandLogRepository by lazy {
        CommandLogRepository(database.commandLogDao())
    }
    val preferencesRepository: UserPreferencesRepository by lazy {
        UserPreferencesRepository(application)
    }
    val modelManager: ModelManager by lazy { ModelManager(application) }
    val audioRecorder: AudioRecorderManager by lazy { AudioRecorderManager(application) }
    val tinyAsrEngine: NativeTinyAsrEngine by lazy { NativeTinyAsrEngine() }
    val commandExecutor: CommandExecutor by lazy { CommandExecutor(application) }
    val assistantEvents = MutableSharedFlow<FloatingAssistantService.AssistantEvent>(extraBufferCapacity = 8)

    @Volatile private var tts: TextToSpeech? = null
    @Volatile private var ttsReady = false

    fun speakOffline(text: String, language: AppLanguage) {
        val current = tts
        if (current == null) {
            tts = TextToSpeech(application) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    ttsReady = true
                    tts?.language = if (language == AppLanguage.ARABIC) Locale.forLanguageTag("ar") else Locale.US
                    tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "alawni_tts")
                }
            }
        } else if (ttsReady) {
            current.language = if (language == AppLanguage.ARABIC) Locale.forLanguageTag("ar") else Locale.US
            current.speak(text, TextToSpeech.QUEUE_FLUSH, null, "alawni_tts")
        }
    }

    fun releaseTts() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        ttsReady = false
    }
}

class VoiceEasyApp : Application() {
    lateinit var container: VoiceEasyContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = VoiceEasyContainer(this)
    }
}
