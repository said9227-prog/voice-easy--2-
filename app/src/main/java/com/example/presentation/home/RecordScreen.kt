package com.example.presentation.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.nativeengine.EngineAvailability
import com.example.core.nativeengine.TinyAsrEventParser
import com.example.domain.model.AppLanguage
import com.example.domain.model.RecordingStatus
import com.example.domain.model.TranscriptionItem
import com.example.presentation.MainUiState
import com.example.ui.components.AnimatedPulseScale
import com.example.ui.components.UiStrings
import com.example.ui.components.VoiceEasyBrandMark
import com.example.ui.components.VoiceWaveform
import com.example.ui.components.formatDuration
import com.example.ui.theme.FinalizedGreen
import com.example.ui.theme.FinalizedGreenContainer
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.PartialAmber
import com.example.ui.theme.PartialAmberContainer
import com.example.ui.theme.RecordingRed
import com.example.ui.theme.RecordingRedContainer

private val SUPPORTED_QUICK_LANGS = listOf(
    "ar" to "العربية",
    "en" to "English",
    "fr" to "Français",
    "de" to "Deutsch",
    "es" to "Español",
    "tr" to "Türkçe",
    "fa" to "فارسی",
    "ur" to "اردو",
)

@Composable
fun RecordScreen(
    uiState: MainUiState,
    strings: UiStrings,
    appLanguage: AppLanguage,
    selectedLangCode: String,
    isModelReady: Boolean,
    waveformBars: List<Float>,
    elapsedMs: Long,
    recentHistory: List<TranscriptionItem>,
    onSelectLanguage: (String) -> Unit,
    onStartRecording: () -> Unit,
    onPauseRecording: () -> Unit,
    onResumeRecording: () -> Unit,
    onStopRecording: () -> Unit,
    onCancelRecording: () -> Unit,
    onTextChange: (String) -> Unit,
    onUndo: () -> Unit,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
    onSave: () -> Unit,
    onClear: () -> Unit,
    onDismissError: () -> Unit,
    onNavigateToModels: () -> Unit,
    onNavigateToHistory: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onOpenHistoryItem: (TranscriptionItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    var langMenuOpen by remember { mutableStateOf(false) }
    var showClearDialog by remember { mutableStateOf(false) }
    var selectAllSignal by remember { mutableStateOf(0) }

    val scrollState = rememberScrollState()
    val isRecording = uiState.recordingStatus == RecordingStatus.RECORDING
    val isPaused = uiState.recordingStatus == RecordingStatus.PAUSED
    val isProcessing = uiState.recordingStatus == RecordingStatus.PROCESSING
    val isBusy = isRecording || isPaused
    val micScale = AnimatedPulseScale(active = isRecording)

    val selectedLangLabel = SUPPORTED_QUICK_LANGS.firstOrNull { it.first == selectedLangCode }?.second
        ?: selectedLangCode.uppercase()

    // Keep native editable TextFieldValue synced with incoming live transcription & select-all action
    var fieldValue by remember(selectAllSignal) {
        val text = uiState.committedText
        val selection = if (selectAllSignal > 0 && text.isNotEmpty()) {
            TextRange(0, text.length)
        } else {
            TextRange(text.length)
        }
        mutableStateOf(TextFieldValue(text = text, selection = selection))
    }
    if (fieldValue.text != uiState.committedText) {
        fieldValue = fieldValue.copy(
            text = uiState.committedText,
            selection = TextRange(uiState.committedText.length),
        )
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text(strings.clearConfirmTitle) },
            text = { Text(strings.clearConfirmBody) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearDialog = false
                        onClear()
                    },
                    modifier = Modifier.testTag("confirm_clear_button"),
                ) {
                    Text(strings.confirm, color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text(strings.dismiss)
                }
            },
        )
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Top bar: Logo + Name + Language chip + Settings
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    VoiceEasyBrandMark(size = 38.dp)
                    Column {
                        Text(
                            text = strings.appName,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Lock,
                                contentDescription = strings.offlineBadge,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(12.dp),
                            )
                            Text(
                                text = strings.offlineBadge,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box {
                        Surface(
                            onClick = { langMenuOpen = true },
                            shape = RoundedCornerShape(100.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.testTag("language_selector_chip"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Translate,
                                    contentDescription = strings.recognitionLanguageTitle,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = selectedLangLabel,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = langMenuOpen,
                            onDismissRequest = { langMenuOpen = false },
                        ) {
                            SUPPORTED_QUICK_LANGS.forEach { (code, label) ->
                                DropdownMenuItem(
                                    text = { Text(label) },
                                    onClick = {
                                        langMenuOpen = false
                                        onSelectLanguage(code)
                                    },
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = onNavigateToSettings,
                        modifier = Modifier.testTag("settings_icon_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = strings.navSettings,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Honest Engine Availability Banner (never fakes transcription!)
            if (uiState.engineAvailability is EngineAvailability.Unavailable) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = PartialAmberContainer,
                    border = BorderStroke(1.dp, PartialAmber.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.WarningAmber,
                            contentDescription = strings.nativeMissingBannerTitle,
                            tint = PartialAmber,
                            modifier = Modifier.size(20.dp),
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = strings.nativeMissingBannerTitle,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = strings.nativeMissingBannerBody,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else if (!isModelReady) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = strings.modelMissingBanner,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            onClick = onNavigateToModels,
                            modifier = Modifier.testTag("banner_go_models_button"),
                        ) {
                            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(strings.goToModels)
                        }
                    }
                }
            }

            // Explicit error card
            AnimatedVisibility(visible = uiState.errorMessage != null) {
                uiState.errorMessage?.let { msg ->
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = RecordingRedContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                color = RecordingRed,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = onDismissError) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = strings.dismiss,
                                    tint = RecordingRed,
                                )
                            }
                        }
                    }
                }
            }

            // Central Studio Recording Surface
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    // Status pill with icon + text (never color alone!)
                    val statusText = when (uiState.recordingStatus) {
                        RecordingStatus.READY -> strings.statusReady
                        RecordingStatus.RECORDING -> strings.statusRecording
                        RecordingStatus.PAUSED -> strings.statusPaused
                        RecordingStatus.PROCESSING -> strings.statusProcessing
                        RecordingStatus.COMPLETED -> strings.statusCompleted
                        RecordingStatus.ERROR -> strings.statusError
                    }
                    val statusColor = when (uiState.recordingStatus) {
                        RecordingStatus.RECORDING -> RecordingRed
                        RecordingStatus.PAUSED -> PartialAmber
                        RecordingStatus.PROCESSING -> PartialAmber
                        RecordingStatus.COMPLETED -> FinalizedGreen
                        RecordingStatus.ERROR -> RecordingRed
                        else -> MaterialTheme.colorScheme.primary
                    }

                    Surface(
                        shape = RoundedCornerShape(100.dp),
                        color = statusColor.copy(alpha = 0.12f),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(statusColor),
                            )
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.labelLarge,
                                color = statusColor,
                            )
                        }
                    }

                    // Duration timer in monospace
                    Text(
                        text = formatDuration(elapsedMs),
                        fontFamily = JetBrainsMono,
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )

                    // Waveform
                    VoiceWaveform(
                        bars = waveformBars,
                        isActive = isRecording,
                        activeColor = RecordingRed,
                        inactiveColor = MaterialTheme.colorScheme.outlineVariant,
                    )

                    // Hero central mic button
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(vertical = 4.dp),
                    ) {
                        Surface(
                            onClick = {
                                when {
                                    isRecording -> onStopRecording()
                                    isPaused -> onResumeRecording()
                                    isProcessing -> onCancelRecording()
                                    else -> onStartRecording()
                                }
                            },
                            shape = CircleShape,
                            color = when {
                                isRecording -> RecordingRed
                                isProcessing -> PartialAmber
                                else -> MaterialTheme.colorScheme.primary
                            },
                            shadowElevation = 6.dp,
                            modifier = Modifier
                                .size(92.dp)
                                .scale(micScale)
                                .testTag("mic_primary_button"),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (isProcessing) {
                                    CircularProgressIndicator(
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        strokeWidth = 3.5.dp,
                                        modifier = Modifier.size(38.dp),
                                    )
                                } else {
                                    Icon(
                                        imageVector = when {
                                            isRecording -> Icons.Filled.Stop
                                            isPaused -> Icons.Filled.PlayArrow
                                            else -> Icons.Filled.Mic
                                        },
                                        contentDescription = if (isRecording) strings.stop else strings.startRecording,
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(40.dp),
                                    )
                                }
                            }
                        }
                    }

                    // Secondary recording controls while active or processing
                    AnimatedVisibility(visible = isBusy || isProcessing) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (isBusy) {
                                FilledTonalButton(
                                    onClick = { if (isRecording) onPauseRecording() else onResumeRecording() },
                                    modifier = Modifier.testTag("pause_resume_button"),
                                ) {
                                    Icon(
                                        imageVector = if (isRecording) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (isRecording) strings.pause else strings.resume)
                                }
                                Button(
                                    onClick = onStopRecording,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = RecordingRed,
                                        contentColor = MaterialTheme.colorScheme.onError,
                                    ),
                                    modifier = Modifier.testTag("stop_recording_button"),
                                ) {
                                    Icon(Icons.Filled.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(strings.stop)
                                }
                            }
                            OutlinedButton(
                                onClick = onCancelRecording,
                                modifier = Modifier.testTag("cancel_recording_button"),
                            ) {
                                Text(strings.cancel)
                            }
                        }
                    }
                }
            }

            // Live partial sentence pill (clearly separated from finalized text)
            AnimatedVisibility(visible = uiState.partialText.isNotBlank()) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = PartialAmberContainer,
                    border = BorderStroke(1.dp, PartialAmber.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = strings.partialLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = PartialAmber,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = uiState.partialText,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            // Editable Transcription Card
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = strings.editMode,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Surface(
                                shape = RoundedCornerShape(100.dp),
                                color = FinalizedGreenContainer,
                            ) {
                                Text(
                                    text = strings.finalLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = FinalizedGreen,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                            }
                        }

                        Text(
                            text = "${TinyAsrEventParser.wordCount(uiState.committedText)} ${strings.wordsUnit}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMono,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    OutlinedTextField(
                        value = fieldValue,
                        onValueChange = { updated ->
                            fieldValue = updated
                            onTextChange(updated.text)
                        },
                        placeholder = {
                            Text(
                                text = strings.transcriptPlaceholder,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                        textStyle = MaterialTheme.typography.bodyLarge,
                        shape = MaterialTheme.shapes.medium,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 148.dp, max = 320.dp)
                            .testTag("transcript_editor_input"),
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Action bar (all touch targets >= 48dp!)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            IconButton(
                                onClick = { onCopy(uiState.committedText) },
                                enabled = uiState.committedText.isNotBlank(),
                                modifier = Modifier.testTag("copy_transcript_button"),
                            ) {
                                Icon(Icons.Filled.ContentCopy, contentDescription = strings.copy)
                            }
                            IconButton(
                                onClick = { onShare(uiState.committedText) },
                                enabled = uiState.committedText.isNotBlank(),
                                modifier = Modifier.testTag("share_transcript_button"),
                            ) {
                                Icon(Icons.Filled.Share, contentDescription = strings.share)
                            }
                            IconButton(
                                onClick = { selectAllSignal++ },
                                enabled = uiState.committedText.isNotBlank(),
                                modifier = Modifier.testTag("select_all_button"),
                            ) {
                                Icon(Icons.Filled.SelectAll, contentDescription = strings.selectAll)
                            }
                            IconButton(
                                onClick = onUndo,
                                enabled = uiState.editorUndoStack.isNotEmpty(),
                                modifier = Modifier.testTag("undo_edit_button"),
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = strings.undo)
                            }
                            IconButton(
                                onClick = { showClearDialog = true },
                                enabled = uiState.committedText.isNotBlank(),
                                modifier = Modifier.testTag("clear_transcript_button"),
                            ) {
                                Icon(
                                    Icons.Filled.DeleteSweep,
                                    contentDescription = strings.clear,
                                    tint = if (uiState.committedText.isNotBlank()) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                            }
                        }

                        FilledTonalIconButton(
                            onClick = onSave,
                            enabled = uiState.committedText.isNotBlank(),
                            modifier = Modifier.testTag("save_transcript_button"),
                        ) {
                            Icon(Icons.Filled.Save, contentDescription = strings.save)
                        }
                    }
                }
            }

            // Recent History preview
            if (recentHistory.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = strings.recentHistory,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    TextButton(onClick = onNavigateToHistory) {
                        Text(strings.viewAll)
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    recentHistory.take(3).forEach { item ->
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenHistoryItem(item) },
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = item.languageCode.uppercase(),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = JetBrainsMono,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                Text(
                                    text = item.text,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            // Subtle offline privacy footer
            Text(
                text = strings.privacyNotice,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp),
            )
            Spacer(Modifier.height(8.dp))
        }
    }
}
