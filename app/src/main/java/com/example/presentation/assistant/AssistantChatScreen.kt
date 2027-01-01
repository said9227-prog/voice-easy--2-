package com.example.presentation.assistant

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.core.command.CommandExecutionStatus
import com.example.data.local.CommandLogEntity
import com.example.domain.model.AppLanguage
import com.example.ui.theme.FinalizedGreen
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.PartialAmber
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AssistantChatScreen(
    appLanguage: AppLanguage,
    logs: List<CommandLogEntity>,
    pendingConfirmationText: String?,
    voiceFeedbackEnabled: Boolean,
    isListening: Boolean = false,
    partialText: String = "",
    onExecuteCommand: (String) -> Unit,
    onConfirmPendingCommand: () -> Unit,
    onDismissPendingCommand: () -> Unit,
    onStartVoiceDictation: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ar = appLanguage == AppLanguage.ARABIC
    var commandInput by remember { mutableStateOf("") }
    val timeFormatter = remember { SimpleDateFormat("HH:mm", Locale.US) }

    val quickSuggestions = remember(ar) {
        if (ar) {
            listOf("افتح الكاميرا", "شغل الفلاش", "أطفئ الفلاش", "ارفع الصوت", "حالة البطارية", "كم الساعة؟")
        } else {
            listOf("Open camera", "Turn on flashlight", "Turn off flashlight", "Volume up", "Battery status", "What time is it?")
        }
    }

    if (pendingConfirmationText != null) {
        AlertDialog(
            onDismissRequest = onDismissPendingCommand,
            icon = {
                Icon(
                    imageVector = Icons.Filled.Security,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.tertiary,
                )
            },
            title = {
                Text(if (ar) "تأكيد أمر حساس" else "Confirm Sensitive Command")
            },
            text = {
                Text(
                    if (ar) {
                        "هل أنت متأكد من تنفيذ الأمر التالي؟\n\"$pendingConfirmationText\""
                    } else {
                        "Are you sure you want to execute this action?\n\"$pendingConfirmationText\""
                    },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = onConfirmPendingCommand,
                    modifier = Modifier.testTag("confirm_sensitive_command_button"),
                ) {
                    Text(if (ar) "تأكيد التنفيذ" else "Confirm")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissPendingCommand) {
                    Text(if (ar) "إلغاء" else "Cancel")
                }
            },
        )
    }

    fun submit() {
        val text = commandInput.trim()
        if (text.isNotEmpty()) {
            onExecuteCommand(text)
            commandInput = ""
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 700.dp)
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (ar) "المساعد الذكي" else "ALAWNI Assistant",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = if (ar) "فهم وتنفيذ الأوامر محلياً دون إنترنت" else "Local offline command interpreter",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (voiceFeedbackEnabled) {
                    Surface(
                        shape = RoundedCornerShape(100.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = "TTS",
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = if (ar) "رد صوتي" else "TTS",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                    }
                }
            }

            // Conversation stream
            if (logs.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(24.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                            modifier = Modifier.size(52.dp),
                        )
                        Text(
                            text = if (ar) "ابدأ بكتابة أمر أو اختيار اقتراح" else "Type a command or tap a suggestion",
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = if (ar) {
                                "مثال: «من فضلك شغل الفلاش» أو «Open camera» أو «حالة البطارية»"
                            } else {
                                "Try \"Please open camera\", \"Volume up\", or \"Battery status\""
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    reverseLayout = true,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(vertical = 8.dp),
                ) {
                    items(logs, key = { it.id }) { entry ->
                        CommandBubblePair(
                            entry = entry,
                            timeText = timeFormatter.format(Date(entry.timestamp)),
                            ar = ar,
                            onReplay = { onExecuteCommand(entry.rawUtterance) },
                        )
                    }
                }
            }

            // Suggestion chips
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 2.dp),
            ) {
                items(quickSuggestions) { sample ->
                    SuggestionChip(
                        onClick = { onExecuteCommand(sample) },
                        label = { Text(sample) },
                    )
                }
            }

            // Live listening indicator pill
            if (isListening) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("assistant_listening_banner"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Mic,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = partialText.ifBlank {
                                if (ar) "تحدث الآن (مثال: إفتح الكاميرا أو الواتس اب)..."
                                else "Speak now (e.g. Open camera or WhatsApp)..."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // Input bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = commandInput,
                    onValueChange = { commandInput = it },
                    placeholder = {
                        Text(if (ar) "اكتب أمراً أو اضغط الميكروفون..." else "Type a command or tap mic...")
                    },
                    singleLine = true,
                    shape = MaterialTheme.shapes.large,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { submit() }),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("assistant_command_input"),
                )
                FilledIconButton(
                    onClick = onStartVoiceDictation,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("assistant_mic_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Mic,
                        contentDescription = if (isListening) {
                            if (ar) "إيقاف الاستماع" else "Stop listening"
                        } else {
                            if (ar) "استماع صوتي" else "Voice input"
                        },
                    )
                }
                FilledIconButton(
                    onClick = ::submit,
                    enabled = commandInput.isNotBlank(),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("assistant_send_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = if (ar) "تنفيذ" else "Run command",
                    )
                }
            }
        }
    }
}

@Composable
private fun CommandBubblePair(
    entry: CommandLogEntity,
    timeText: String,
    ar: Boolean,
    onReplay: () -> Unit,
) {
    val isSuccess = entry.status == CommandExecutionStatus.EXECUTED.name
    val isNeedsConfirm = entry.status == CommandExecutionStatus.NEEDS_CONFIRMATION.name
    val statusColor = when {
        isSuccess -> FinalizedGreen
        isNeedsConfirm -> PartialAmber
        else -> MaterialTheme.colorScheme.error
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // User bubble
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp, 4.dp, 18.dp, 18.dp),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.widthIn(max = 320.dp),
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Text(
                        text = entry.rawUtterance,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Text(
                        text = timeText,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = JetBrainsMono,
                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.78f),
                    )
                }
            }
        }

        // Assistant response bubble
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Start,
            verticalAlignment = Alignment.Bottom,
        ) {
            Surface(
                shape = RoundedCornerShape(4.dp, 18.dp, 18.dp, 18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.widthIn(max = 360.dp),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = if (isSuccess) Icons.Filled.CheckCircle else Icons.Filled.ErrorOutline,
                            contentDescription = entry.status,
                            tint = statusColor,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = entry.understoodAction,
                            style = MaterialTheme.typography.labelMedium,
                            color = statusColor,
                        )
                    }
                    Text(
                        text = entry.resultMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
            IconButton(
                onClick = onReplay,
                modifier = Modifier.testTag("replay_cmd_${entry.id}"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Replay,
                    contentDescription = if (ar) "إعادة تنفيذ الأمر" else "Re-run command",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
