package com.example.service

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.example.VoiceEasyApp
import com.example.core.command.VoiceCommandRecognizer
import com.example.domain.model.AppLanguage
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/**
 * Invisible, zero-flicker single-instance Activity trampoline used solely when:
 * 1. The user taps the floating microphone bubble without RECORD_AUDIO granted yet.
 * 2. Android 12–16 restricts starting [android.speech.SpeechRecognizer] from a background service.
 *
 * Streams live status/RMS/partial/final events straight back to [FloatingAssistantService]
 * and finishes immediately after the command ends.
 */
class VoiceCommandActivity : Activity() {

    private var recognizer: VoiceCommandRecognizer? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var currentLanguage: AppLanguage = AppLanguage.ARABIC
    private var autoFinishRunnable: Runnable? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        overridePendingTransition(0, 0)

        currentLanguage = runCatching {
            val code = intent?.getStringExtra(EXTRA_LANGUAGE_CODE)
            if (code != null) {
                AppLanguage.fromCode(code)
            } else {
                val app = application as VoiceEasyApp
                runBlocking { app.container.preferencesRepository.preferences.first().appLanguage }
            }
        }.getOrDefault(AppLanguage.ARABIC)

        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED

        if (!granted) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.RECORD_AUDIO),
                REQ_MIC,
            )
            return
        }

        beginRecognition()
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent?.action == ACTION_CANCEL) {
            cancelAndFinish()
            return
        }
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            beginRecognition()
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_MIC) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                beginRecognition()
            } else {
                callback?.onVoiceError(
                    if (currentLanguage == AppLanguage.ARABIC) "تم رفض إذن الميكروفون."
                    else "Microphone permission denied.",
                )
                finishQuietly()
            }
        }
    }

    private fun beginRecognition() {
        isActive = true
        activeInstance = this
        cancelTimeout()

        val r = VoiceCommandRecognizer(
            context = this,
            listener = object : VoiceCommandRecognizer.Listener {
                override fun onReadyForSpeech() {
                    callback?.onVoiceReady()
                }

                override fun onRmsLevel(normalized: Float) {
                    callback?.onVoiceRms(normalized)
                }

                override fun onPartialResult(text: String) {
                    callback?.onVoicePartial(text)
                }

                override fun onResults(candidates: List<String>) {
                    callback?.onVoiceCandidates(candidates)
                    finishQuietly()
                }

                override fun onError(errorCode: Int, messageAr: String, messageEn: String) {
                    callback?.onVoiceError(
                        if (currentLanguage == AppLanguage.ARABIC) messageAr else messageEn,
                    )
                    finishQuietly()
                }
            },
        )
        recognizer?.destroy()
        recognizer = r
        r.startListening(currentLanguage)

        // Safety timeout so invisible Activity never lingers
        val runnable = Runnable { cancelAndFinish() }
        autoFinishRunnable = runnable
        mainHandler.postDelayed(runnable, MAX_SESSION_MS)
    }

    fun cancelFromService() {
        cancelAndFinish()
    }

    private fun cancelAndFinish() {
        recognizer?.cancel()
        finishQuietly()
    }

    private fun cancelTimeout() {
        autoFinishRunnable?.let { mainHandler.removeCallbacks(it) }
        autoFinishRunnable = null
    }

    private fun finishQuietly() {
        cancelTimeout()
        isActive = false
        if (activeInstance === this) activeInstance = null
        finish()
        overridePendingTransition(0, 0)
    }

    override fun onDestroy() {
        cancelTimeout()
        recognizer?.destroy()
        recognizer = null
        isActive = false
        if (activeInstance === this) activeInstance = null
        super.onDestroy()
    }

    interface Callback {
        fun onVoiceReady()
        fun onVoiceRms(level: Float)
        fun onVoicePartial(text: String)
        fun onVoiceCandidates(candidates: List<String>)
        fun onVoiceError(message: String)
    }

    companion object {
        const val ACTION_CANCEL = "com.voiceeasy.app.action.VOICE_ACTIVITY_CANCEL"
        const val EXTRA_LANGUAGE_CODE = "language_code"
        private const val REQ_MIC = 5102
        private const val MAX_SESSION_MS = 18_000L

        @Volatile
        var isActive: Boolean = false
            private set

        @Volatile
        var activeInstance: VoiceCommandActivity? = null
            private set

        @Volatile
        var callback: Callback? = null

        fun launch(context: Context, language: AppLanguage) {
            val intent = Intent(context, VoiceCommandActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
                putExtra(EXTRA_LANGUAGE_CODE, language.code)
            }
            context.startActivity(intent)
        }
    }
}
