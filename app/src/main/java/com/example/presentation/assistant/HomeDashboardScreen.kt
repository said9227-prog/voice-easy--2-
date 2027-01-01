package com.example.presentation.assistant

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BubbleChart
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.OfflineBolt
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.nativeengine.EngineAvailability
import com.example.data.local.CommandLogEntity
import com.example.domain.model.AppLanguage
import com.example.domain.model.TranscriptionItem
import com.example.ui.theme.FinalizedGreen
import com.example.ui.theme.FinalizedGreenContainer
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.PartialAmber
import com.example.ui.theme.PartialAmberContainer

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeDashboardScreen(
    appLanguage: AppLanguage,
    engineAvailability: EngineAvailability,
    isServiceRunning: Boolean,
    isBubbleVisible: Boolean,
    hasMicPermission: Boolean,
    hasOverlayPermission: Boolean,
    hasNotificationPermission: Boolean,
    isAccessibilityEnabled: Boolean,
    isModelReady: Boolean,
    lastCommand: CommandLogEntity?,
    recentTranscripts: List<TranscriptionItem>,
    onToggleService: () -> Unit,
    onRequestMicPermission: () -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenAssistant: () -> Unit,
    onOpenDictation: () -> Unit,
    onOpenCommands: () -> Unit,
    onOpenFloatingLens: () -> Unit,
    onOpenModels: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenTranscript: (TranscriptionItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ar = appLanguage == AppLanguage.ARABIC
    val nativeReady = engineAvailability is EngineAvailability.Ready

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Brand header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "ALAWNI VOICE",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = if (ar) "العوني للصوت — مساعدك الذكي دون إنترنت" else "Offline Arabic & English Voice Assistant",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(100.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.OfflineBolt,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = if (ar) "100% محلي" else "100% Offline",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                }
            }

            // Hero status card
            item {
                Surface(
                    shape = MaterialTheme.shapes.extraLarge,
                    tonalElevation = 1.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                                        MaterialTheme.colorScheme.surface,
                                    ),
                                ),
                            )
                            .padding(18.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.BubbleChart,
                                        contentDescription = "ALAWNI VOICE",
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(28.dp),
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = when {
                                            isServiceRunning && isBubbleVisible ->
                                                if (ar) "النافذة العائمة نشطة" else "Floating Assistant Active"
                                            isServiceRunning ->
                                                if (ar) "الخدمة تعمل (الدائرة مخفية)" else "Service Running (Bubble Hidden)"
                                            else ->
                                                if (ar) "النافذة العائمة متوقفة" else "Floating Assistant Stopped"
                                        },
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = if (nativeReady) {
                                            if (ar) "محرك TinyASR الأصلي جاهز للتفريغ" else "Native TinyASR engine ready"
                                        } else {
                                            if (ar) "محرك TinyASR غير مدمج في هذه الحزمة (الأوامر النصية تعمل)" else "TinyASR native lib unavailable (text commands work)"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Button(
                                    onClick = onToggleService,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("home_toggle_assistant_button"),
                                    colors = if (isServiceRunning) {
                                        ButtonDefaults.buttonColors(
                                            containerColor = MaterialTheme.colorScheme.secondary,
                                        )
                                    } else {
                                        ButtonDefaults.buttonColors()
                                    },
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Layers,
                                        contentDescription = null,
                                        modifier = Modifier
                                            .padding(end = 6.dp)
                                            .size(18.dp),
                                    )
                                    Text(
                                        text = if (isServiceRunning) {
                                            if (ar) "إيقاف المساعد" else "Stop Bubble"
                                        } else {
                                            if (ar) "تشغيل المساعد" else "Start Bubble"
                                        },
                                        maxLines = 1,
                                    )
                                }
                                FilledTonalButton(
                                    onClick = onOpenAssistant,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("home_open_assistant_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.AutoAwesome,
                                        contentDescription = null,
                                        modifier = Modifier
                                            .padding(end = 6.dp)
                                            .size(18.dp),
                                    )
                                    Text(if (ar) "مركز الأوامر" else "Assistant", maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }

            // Permissions checklist pills
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (ar) "حالة الأذونات والجاهزية" else "Permissions & Readiness",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        StatusPill(
                            label = if (ar) "الميكروفون" else "Microphone",
                            granted = hasMicPermission,
                            icon = Icons.Filled.Mic,
                            onClick = onRequestMicPermission,
                            testTag = "perm_mic_pill",
                        )
                        StatusPill(
                            label = if (ar) "الظهور فوق التطبيقات" else "Overlay",
                            granted = hasOverlayPermission,
                            icon = Icons.Filled.Layers,
                            onClick = onRequestOverlayPermission,
                            testTag = "perm_overlay_pill",
                        )
                        StatusPill(
                            label = if (ar) "الإشعارات" else "Notifications",
                            granted = hasNotificationPermission,
                            icon = Icons.Filled.Notifications,
                            onClick = onRequestNotificationPermission,
                            testTag = "perm_notif_pill",
                        )
                        StatusPill(
                            label = if (ar) "الوصول (اختياري)" else "Accessibility (Opt)",
                            granted = isAccessibilityEnabled,
                            icon = Icons.Filled.AccessibilityNew,
                            onClick = onOpenAccessibilitySettings,
                            testTag = "perm_access_pill",
                        )
                        StatusPill(
                            label = if (ar) "نموذج اللغة" else "Model Pack",
                            granted = isModelReady,
                            icon = Icons.Filled.CloudDownload,
                            onClick = onOpenModels,
                            testTag = "perm_model_pill",
                        )
                    }
                }
            }

            // Last executed command card
            lastCommand?.let { cmd ->
                item {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenAssistant)
                            .testTag("home_last_command_card"),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = if (ar) "آخر أمر تم تنفيذه" else "Last Executed Command",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = cmd.rawUtterance,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${cmd.understoodAction} • ${cmd.resultMessage}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            // Quick Actions Grid
            item {
                Text(
                    text = if (ar) "أقسام ALAWNI VOICE" else "Quick Actions",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        QuickActionCard(
                            title = if (ar) "تحويل الصوت لنص" else "Voice to Text",
                            subtitle = if (ar) "محرك TinyASR المحلي" else "Local TinyASR",
                            icon = Icons.Filled.Mic,
                            onClick = onOpenDictation,
                            testTag = "quick_dictation",
                            modifier = Modifier.weight(1f),
                        )
                        QuickActionCard(
                            title = if (ar) "العدسة العائمة" else "Floating Lens",
                            subtitle = if (ar) "الحجم والشفافية والموقع" else "Size & Overlay",
                            icon = Icons.Filled.Layers,
                            onClick = onOpenFloatingLens,
                            testTag = "quick_floating_lens",
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        QuickActionCard(
                            title = if (ar) "دليل الأوامر" else "Command Center",
                            subtitle = if (ar) "8 فئات عربية/إنجليزية" else "8 Bilingual Categories",
                            icon = Icons.Filled.Terminal,
                            onClick = onOpenCommands,
                            testTag = "quick_commands",
                            modifier = Modifier.weight(1f),
                        )
                        QuickActionCard(
                            title = if (ar) "نماذج اللغات" else "Offline Models",
                            subtitle = if (ar) "تنزيل والتحقق SHA-256" else "Official TinyASR Packs",
                            icon = Icons.Filled.CloudDownload,
                            onClick = onOpenModels,
                            testTag = "quick_models",
                            modifier = Modifier.weight(1f),
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenSettings,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("quick_settings_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = null,
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .size(18.dp),
                        )
                        Text(if (ar) "الإعدادات والخصوصية والتراخيص" else "Settings, Privacy & Licenses")
                    }
                }
            }

            // Recent transcripts
            if (recentTranscripts.isNotEmpty()) {
                item {
                    Text(
                        text = if (ar) "أحدث التفريغات المحفوظة" else "Recent Transcripts",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                items(recentTranscripts.take(3), key = { it.id }) { item ->
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenTranscript(item) },
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = item.text,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(
                                text = item.languageCode.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = JetBrainsMono,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(4.dp)) }
        }
    }
}

@Composable
private fun StatusPill(
    label: String,
    granted: Boolean,
    icon: ImageVector,
    onClick: () -> Unit,
    testTag: String,
) {
    val bg = if (granted) FinalizedGreenContainer else PartialAmberContainer
    val fg = if (granted) FinalizedGreen else PartialAmber
    Surface(
        shape = RoundedCornerShape(100.dp),
        color = bg,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = if (granted) Icons.Filled.CheckCircle else icon,
                contentDescription = label,
                tint = fg,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            if (!granted) {
                Icon(
                    imageVector = Icons.Filled.WarningAmber,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}

@Composable
private fun QuickActionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(40.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
