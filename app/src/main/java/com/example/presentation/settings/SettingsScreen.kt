package com.example.presentation.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.data.preferences.UserPrefs
import com.example.domain.model.AppLanguage
import com.example.domain.model.PerformanceMode
import com.example.domain.model.ThemeMode
import com.example.domain.model.TinyAsrModelSpec
import com.example.ui.components.UiStrings
import com.example.ui.theme.JetBrainsMono

@Composable
fun SettingsScreen(
    prefs: UserPrefs,
    strings: UiStrings,
    onSetAppLanguage: (AppLanguage) -> Unit,
    onSetRecognitionLanguage: (String) -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetPerformanceMode: (PerformanceMode) -> Unit,
    onSetSaveAudio: (Boolean) -> Unit,
    onSetAutoSave: (Boolean) -> Unit,
    onSetHapticFeedback: (Boolean) -> Unit,
    onSetVoiceFeedbackTts: (Boolean) -> Unit,
    onSetFontScaleLevel: (Float) -> Unit,
    onOpenFloatingLens: () -> Unit,
    onOpenModels: () -> Unit,
    onClearAllData: () -> Unit,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    if (onBack != null) {
        BackHandler(onBack = onBack)
    }
    val ar = prefs.appLanguage == AppLanguage.ARABIC
    var showLicenses by remember { mutableStateOf(false) }
    var showClearDataConfirm by remember { mutableStateOf(false) }

    if (showClearDataConfirm) {
        AlertDialog(
            onDismissRequest = { showClearDataConfirm = false },
            title = { Text(strings.clearAllData) },
            text = { Text(strings.clearAllDataConfirm) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearDataConfirm = false
                        onClearAllData()
                    },
                    modifier = Modifier.testTag("confirm_clear_all_data_button"),
                ) {
                    Text(strings.confirm, color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDataConfirm = false }) {
                    Text(strings.dismiss)
                }
            },
        )
    }

    if (showLicenses) {
        AlertDialog(
            onDismissRequest = { showLicenses = false },
            title = { Text(strings.licensesTitle) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "ALAWNI VOICE v${BuildConfig.VERSION_NAME} (${BuildConfig.APPLICATION_ID})",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = "TinyASR Speech Engine (dkaraush/tinyasr)\n" +
                            "Pinned commit: ${TinyAsrModelSpec.TINYASR_COMMIT}\n" +
                            "License: Apache License 2.0 (verified in repository LICENSE and Cargo.toml).\n" +
                            "Note: Earlier repository history referenced GPL-3.0 with LICENSE-EXCEPTION.md before migrating to Apache-2.0; confirm compliance with the exact pinned revision before commercial redistribution.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    HorizontalDivider()
                    Text(
                        text = "TinyASR Runtime Models (TelegramMessenger/TinyASR)\n" +
                            "Pinned HF revision: ${TinyAsrModelSpec.HF_MODEL_REVISION}\n" +
                            "License: Apache License 2.0.\n" +
                            "Training corpus attribution: YODAS v3 (ESPnet, CC BY 3.0).",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    HorizontalDivider()
                    Text(
                        text = "Silero VAD (snakers4/silero-vad)\nLicense: MIT License.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    HorizontalDivider()
                    Text(
                        text = "AndroidX, Jetpack Compose, Room, DataStore, OkHttp, Kotlin Coroutines\n" +
                            "License: Apache License 2.0.\n\n" +
                            "Fonts: IBM Plex Sans Arabic & JetBrains Mono\n" +
                            "License: SIL Open Font License 1.1.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showLicenses = false }) {
                    Text(strings.dismiss)
                }
            },
        )
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(top = 12.dp, bottom = 28.dp),
        ) {
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (onBack != null) {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_button")) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = if (ar) "رجوع" else "Back",
                            )
                        }
                    }
                    Text(
                        text = strings.navSettings,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            // ALAWNI shortcuts
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = onOpenFloatingLens,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_open_lens_button"),
                    ) {
                        Icon(Icons.Filled.Layers, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
                        Text(if (ar) "العدسة العائمة" else "Floating Lens")
                    }
                    OutlinedButton(
                        onClick = onOpenModels,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_open_models_button"),
                    ) {
                        Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
                        Text(strings.navModels)
                    }
                }
            }

            // Interface language
            item {
                SettingsCard(title = strings.appLanguageTitle) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppLanguage.entries.forEach { lang ->
                            FilterChip(
                                selected = prefs.appLanguage == lang,
                                onClick = { onSetAppLanguage(lang) },
                                label = { Text(lang.displayNameNative) },
                                modifier = Modifier.testTag("app_lang_${lang.code}"),
                            )
                        }
                    }
                }
            }

            // Default recognition language
            item {
                SettingsCard(title = strings.recognitionLanguageTitle) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("ar" to "العربية", "en" to "English", "fr" to "Français", "tr" to "Türkçe")
                            .forEach { (code, label) ->
                                FilterChip(
                                    selected = prefs.recognitionLanguage == code,
                                    onClick = { onSetRecognitionLanguage(code) },
                                    label = { Text(label) },
                                )
                            }
                    }
                }
            }

            // Theme
            item {
                SettingsCard(title = strings.themeTitle) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = prefs.themeMode == ThemeMode.LIGHT,
                            onClick = { onSetThemeMode(ThemeMode.LIGHT) },
                            label = { Text(strings.themeLight) },
                            modifier = Modifier.testTag("theme_light_chip"),
                        )
                        FilterChip(
                            selected = prefs.themeMode == ThemeMode.DARK,
                            onClick = { onSetThemeMode(ThemeMode.DARK) },
                            label = { Text(strings.themeDark) },
                            modifier = Modifier.testTag("theme_dark_chip"),
                        )
                        FilterChip(
                            selected = prefs.themeMode == ThemeMode.SYSTEM,
                            onClick = { onSetThemeMode(ThemeMode.SYSTEM) },
                            label = { Text(strings.themeSystem) },
                            modifier = Modifier.testTag("theme_system_chip"),
                        )
                    }
                }
            }

            // Performance Mode mapped directly to TinyASR C API
            item {
                SettingsCard(title = strings.performanceTitle) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = prefs.performanceMode == PerformanceMode.BATTERY_SAVER,
                            onClick = { onSetPerformanceMode(PerformanceMode.BATTERY_SAVER) },
                            label = { Text(strings.perfBattery) },
                        )
                        FilterChip(
                            selected = prefs.performanceMode == PerformanceMode.BALANCED,
                            onClick = { onSetPerformanceMode(PerformanceMode.BALANCED) },
                            label = { Text(strings.perfBalanced) },
                        )
                        FilterChip(
                            selected = prefs.performanceMode == PerformanceMode.PERFORMANCE,
                            onClick = { onSetPerformanceMode(PerformanceMode.PERFORMANCE) },
                            label = { Text(strings.perfHigh) },
                        )
                    }
                    Text(
                        text = "${strings.perfNote}\n(threads=${prefs.performanceMode.threads}, beam=${prefs.performanceMode.beamWidth}, low_cpu=${if (prefs.performanceMode.lowCpu) 1 else 0})",
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = JetBrainsMono,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Audio & Auto-save toggles
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(strings.saveAudioTitle, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    strings.saveAudioDesc,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = prefs.saveOriginalAudio,
                                onCheckedChange = onSetSaveAudio,
                                modifier = Modifier.testTag("save_audio_switch"),
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(strings.autoSaveTitle, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    strings.autoSaveDesc,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = prefs.autoSaveTranscriptions,
                                onCheckedChange = onSetAutoSave,
                                modifier = Modifier.testTag("auto_save_switch"),
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(
                                    if (ar) "الاهتزاز التفاعلي" else "Haptic Feedback",
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                Text(
                                    if (ar) "اهتزاز خفيف عند لمس الدائرة العائمة أو بدء الاستماع" else "Subtle vibration when tapping bubble or starting to listen",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = prefs.hapticFeedback,
                                onCheckedChange = onSetHapticFeedback,
                                modifier = Modifier.testTag("haptic_feedback_switch"),
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(
                                    if (ar) "الرد الصوتي دون إنترنت (TTS)" else "Offline Voice Feedback (TTS)",
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                Text(
                                    if (ar) "ينطق المساعد نتيجة الأمر باستخدام محرك النظام المحلي" else "Speaks command results using Android local TTS",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = prefs.voiceFeedbackTts,
                                onCheckedChange = onSetVoiceFeedbackTts,
                                modifier = Modifier.testTag("voice_tts_switch"),
                            )
                        }
                    }
                }
            }

            // Font Scale
            item {
                SettingsCard(title = if (ar) "حجم الخط داخل التطبيق" else "App Font Scale") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0.9f to "90%", 1.0f to "100%", 1.15f to "115%", 1.25f to "125%").forEach { (scale, label) ->
                            FilterChip(
                                selected = kotlin.math.abs(prefs.fontScaleLevel - scale) < 0.02f,
                                onClick = { onSetFontScaleLevel(scale) },
                                label = { Text(label) },
                            )
                        }
                    }
                }
            }

            // About & Licenses
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Filled.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column {
                                Text(strings.aboutTitle, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "v${BuildConfig.VERSION_NAME} • ${BuildConfig.APPLICATION_ID} • Native built: ${BuildConfig.TINYASR_NATIVE_BUILT}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = JetBrainsMono,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = { showLicenses = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("open_licenses_button"),
                        ) {
                            Icon(Icons.Filled.Gavel, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                            Text(strings.licensesTitle)
                        }

                        OutlinedButton(
                            onClick = { showClearDataConfirm = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("clear_all_data_button"),
                        ) {
                            Icon(
                                Icons.Filled.DeleteForever,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(end = 8.dp),
                            )
                            Text(strings.clearAllData, color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            content()
        }
    }
}
