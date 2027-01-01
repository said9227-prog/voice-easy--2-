package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.AppLanguage
import com.example.domain.model.PerformanceMode
import com.example.domain.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.voiceEasyDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "voice_easy_preferences",
)

data class UserPrefs(
    val appLanguage: AppLanguage = AppLanguage.ARABIC,
    val recognitionLanguage: String = "ar",
    val themeMode: ThemeMode = ThemeMode.LIGHT,
    val performanceMode: PerformanceMode = PerformanceMode.BALANCED,
    val saveOriginalAudio: Boolean = false,
    val autoSaveTranscriptions: Boolean = true,
    // ALAWNI VOICE Assistant & Floating Lens settings
    val overlayAutoStart: Boolean = false,
    val overlaySizeDp: Int = 58,
    val overlayOpacity: Float = 0.94f,
    val overlayLastX: Int = 24,
    val overlayLastY: Int = 360,
    val listenTimeoutSeconds: Int = 12,
    val hapticFeedback: Boolean = true,
    val voiceFeedbackTts: Boolean = false,
    val fontScaleLevel: Float = 1.0f,
)

class UserPreferencesRepository(private val dataStore: DataStore<Preferences>) {

    constructor(context: Context) : this(context.applicationContext.voiceEasyDataStore)

    private object Keys {
        val APP_LANGUAGE = stringPreferencesKey("app_language")
        val RECOGNITION_LANGUAGE = stringPreferencesKey("recognition_language")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val PERFORMANCE_MODE = stringPreferencesKey("performance_mode")
        val SAVE_ORIGINAL_AUDIO = booleanPreferencesKey("save_original_audio")
        val AUTO_SAVE = booleanPreferencesKey("auto_save_transcriptions")
        val OVERLAY_AUTO_START = booleanPreferencesKey("overlay_auto_start")
        val OVERLAY_SIZE_DP = intPreferencesKey("overlay_size_dp")
        val OVERLAY_OPACITY = floatPreferencesKey("overlay_opacity")
        val OVERLAY_X = intPreferencesKey("overlay_last_x")
        val OVERLAY_Y = intPreferencesKey("overlay_last_y")
        val LISTEN_TIMEOUT = intPreferencesKey("listen_timeout_seconds")
        val HAPTIC_FEEDBACK = booleanPreferencesKey("haptic_feedback")
        val VOICE_FEEDBACK_TTS = booleanPreferencesKey("voice_feedback_tts")
        val FONT_SCALE = floatPreferencesKey("font_scale_level")
    }

    val preferences: Flow<UserPrefs> = dataStore.data.map { prefs ->
        UserPrefs(
            appLanguage = AppLanguage.fromCode(prefs[Keys.APP_LANGUAGE] ?: AppLanguage.ARABIC.code),
            recognitionLanguage = prefs[Keys.RECOGNITION_LANGUAGE] ?: "ar",
            themeMode = ThemeMode.fromKey(prefs[Keys.THEME_MODE] ?: ThemeMode.LIGHT.key),
            performanceMode = PerformanceMode.fromKey(
                prefs[Keys.PERFORMANCE_MODE] ?: PerformanceMode.BALANCED.key,
            ),
            saveOriginalAudio = prefs[Keys.SAVE_ORIGINAL_AUDIO] ?: false,
            autoSaveTranscriptions = prefs[Keys.AUTO_SAVE] ?: true,
            overlayAutoStart = prefs[Keys.OVERLAY_AUTO_START] ?: false,
            overlaySizeDp = (prefs[Keys.OVERLAY_SIZE_DP] ?: 58).coerceIn(48, 84),
            overlayOpacity = (prefs[Keys.OVERLAY_OPACITY] ?: 0.94f).coerceIn(0.45f, 1.0f),
            overlayLastX = prefs[Keys.OVERLAY_X] ?: 24,
            overlayLastY = prefs[Keys.OVERLAY_Y] ?: 360,
            listenTimeoutSeconds = (prefs[Keys.LISTEN_TIMEOUT] ?: 12).coerceIn(5, 30),
            hapticFeedback = prefs[Keys.HAPTIC_FEEDBACK] ?: true,
            voiceFeedbackTts = prefs[Keys.VOICE_FEEDBACK_TTS] ?: false,
            fontScaleLevel = (prefs[Keys.FONT_SCALE] ?: 1.0f).coerceIn(0.9f, 1.25f),
        )
    }

    suspend fun setAppLanguage(language: AppLanguage) {
        dataStore.edit { it[Keys.APP_LANGUAGE] = language.code }
    }

    suspend fun setRecognitionLanguage(langCode: String) {
        dataStore.edit { it[Keys.RECOGNITION_LANGUAGE] = langCode }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[Keys.THEME_MODE] = mode.key }
    }

    suspend fun setPerformanceMode(mode: PerformanceMode) {
        dataStore.edit { it[Keys.PERFORMANCE_MODE] = mode.key }
    }

    suspend fun setSaveOriginalAudio(enabled: Boolean) {
        dataStore.edit { it[Keys.SAVE_ORIGINAL_AUDIO] = enabled }
    }

    suspend fun setAutoSaveTranscriptions(enabled: Boolean) {
        dataStore.edit { it[Keys.AUTO_SAVE] = enabled }
    }

    suspend fun setOverlayAutoStart(enabled: Boolean) {
        dataStore.edit { it[Keys.OVERLAY_AUTO_START] = enabled }
    }

    suspend fun setOverlaySizeDp(sizeDp: Int) {
        dataStore.edit { it[Keys.OVERLAY_SIZE_DP] = sizeDp.coerceIn(48, 84) }
    }

    suspend fun setOverlayOpacity(opacity: Float) {
        dataStore.edit { it[Keys.OVERLAY_OPACITY] = opacity.coerceIn(0.45f, 1.0f) }
    }

    suspend fun setOverlayPosition(x: Int, y: Int) {
        dataStore.edit {
            it[Keys.OVERLAY_X] = x
            it[Keys.OVERLAY_Y] = y
        }
    }

    suspend fun setListenTimeoutSeconds(seconds: Int) {
        dataStore.edit { it[Keys.LISTEN_TIMEOUT] = seconds.coerceIn(5, 30) }
    }

    suspend fun setHapticFeedback(enabled: Boolean) {
        dataStore.edit { it[Keys.HAPTIC_FEEDBACK] = enabled }
    }

    suspend fun setVoiceFeedbackTts(enabled: Boolean) {
        dataStore.edit { it[Keys.VOICE_FEEDBACK_TTS] = enabled }
    }

    suspend fun setFontScaleLevel(scale: Float) {
        dataStore.edit { it[Keys.FONT_SCALE] = scale.coerceIn(0.9f, 1.25f) }
    }

    suspend fun clearAll() {
        dataStore.edit { it.clear() }
    }
}
