package com.example.presentation.floating

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.BubbleChart
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.preferences.UserPrefs
import com.example.domain.model.AppLanguage
import com.example.ui.theme.JetBrainsMono
import kotlin.math.roundToInt

@Composable
fun FloatingLensScreen(
    prefs: UserPrefs,
    isServiceRunning: Boolean,
    isBubbleVisible: Boolean,
    hasOverlayPermission: Boolean,
    hasNotificationPermission: Boolean,
    isAccessibilityEnabled: Boolean,
    onBack: () -> Unit,
    onStartService: () -> Unit,
    onStopService: () -> Unit,
    onToggleBubbleVisibility: () -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onSetOverlayAutoStart: (Boolean) -> Unit,
    onSetOverlaySizeDp: (Int) -> Unit,
    onSetOverlayOpacity: (Float) -> Unit,
    onSetListenTimeoutSeconds: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)
    val ar = prefs.appLanguage == AppLanguage.ARABIC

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
            contentPadding = PaddingValues(top = 8.dp, bottom = 28.dp),
        ) {
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("floating_lens_back")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = if (ar) "رجوع" else "Back",
                        )
                    }
                    Text(
                        text = if (ar) "إعدادات النافذة العائمة" else "Floating Lens",
                        style = MaterialTheme.typography.headlineSmall,
                    )
                }
            }

            // Live Bubble Preview
            item {
                Surface(
                    shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 20.dp, horizontal = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(96.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(prefs.overlaySizeDp.dp)
                                    .alpha(prefs.overlayOpacity)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                                    .border(2.dp, MaterialTheme.colorScheme.onPrimary, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.BubbleChart,
                                    contentDescription = "ALAWNI VOICE Bubble Preview",
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size((prefs.overlaySizeDp * 0.45f).dp),
                                )
                            }
                        }
                        Text(
                            text = "${prefs.overlaySizeDp} dp • ${(prefs.overlayOpacity * 100).roundToInt()}%",
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = JetBrainsMono,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = if (ar) {
                                "ضغطة واحدة: استماع وتنفيذ فوري • ضغطة مطوّلة: لوحة الكتابة"
                            } else {
                                "Tap: Instant voice command • Long-press: Typing panel"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Service Controls
            item {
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
                        Text(
                            text = if (ar) "التحكم في الخدمة" else "Service Controls",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Button(
                                onClick = if (isServiceRunning) onStopService else onStartService,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("lens_service_toggle_button"),
                            ) {
                                Text(
                                    if (isServiceRunning) {
                                        if (ar) "إيقاف الخدمة" else "Stop Service"
                                    } else {
                                        if (ar) "تشغيل الخدمة" else "Start Service"
                                    },
                                )
                            }
                            FilledTonalButton(
                                onClick = onToggleBubbleVisibility,
                                enabled = isServiceRunning,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("lens_visibility_toggle_button"),
                            ) {
                                Icon(
                                    imageVector = if (isBubbleVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = null,
                                    modifier = Modifier
                                        .size(18.dp)
                                        .padding(end = 6.dp),
                                )
                                Text(
                                    if (isBubbleVisible) {
                                        if (ar) "إخفاء الدائرة" else "Hide"
                                    } else {
                                        if (ar) "إظهار الدائرة" else "Show"
                                    },
                                )
                            }
                        }
                    }
                }
            }

            // Required & optional permissions
            item {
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
                        Text(
                            text = if (ar) "الأذونات" else "Permissions",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        OutlinedButton(
                            onClick = onRequestOverlayPermission,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("lens_overlay_perm_button"),
                        ) {
                            Icon(Icons.Filled.Layers, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                            Text(
                                if (hasOverlayPermission) {
                                    if (ar) "الظهور فوق التطبيقات: مفعّل" else "Overlay Permission: Granted"
                                } else {
                                    if (ar) "منح إذن الظهور فوق التطبيقات" else "Grant Overlay Permission"
                                },
                            )
                        }
                        OutlinedButton(
                            onClick = onRequestNotificationPermission,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("lens_notif_perm_button"),
                        ) {
                            Icon(Icons.Filled.Notifications, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                            Text(
                                if (hasNotificationPermission) {
                                    if (ar) "الإشعار الدائم: مسموح" else "Notifications: Allowed"
                                } else {
                                    if (ar) "تفعيل الإشعار الدائم" else "Enable Notification Permission"
                                },
                            )
                        }
                        OutlinedButton(
                            onClick = onOpenAccessibilitySettings,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("lens_access_perm_button"),
                        ) {
                            Icon(Icons.Filled.AccessibilityNew, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                            Text(
                                if (isAccessibilityEnabled) {
                                    if (ar) "خدمة الوصول الاختيارية: مفعّلة" else "Accessibility (Optional): Enabled"
                                } else {
                                    if (ar) "إعداد خدمة الوصول الاختيارية (للرجوع والقفل)" else "Setup Accessibility (Recents & Lock)"
                                },
                            )
                        }
                        Text(
                            text = if (ar) {
                                "ملاحظة خصوصية: خدمة الوصول مضبوطة بـ canRetrieveWindowContent=false ولا تقرأ محتوى أي تطبيق."
                            } else {
                                "Privacy note: Accessibility runs with canRetrieveWindowContent=false and never reads screen content."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Appearance sliders
            item {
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
                        Text(
                            text = if (ar) "تخصيص الدائرة" else "Bubble Customization",
                            style = MaterialTheme.typography.titleSmall,
                        )

                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(if (ar) "الحجم" else "Size", style = MaterialTheme.typography.bodySmall)
                                Text(
                                    "${prefs.overlaySizeDp} dp",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = JetBrainsMono,
                                )
                            }
                            Slider(
                                value = prefs.overlaySizeDp.toFloat(),
                                onValueChange = { onSetOverlaySizeDp(it.roundToInt()) },
                                valueRange = 48f..84f,
                                modifier = Modifier.height(48.dp),
                            )
                        }

                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(if (ar) "الشفافية" else "Opacity", style = MaterialTheme.typography.bodySmall)
                                Text(
                                    "${(prefs.overlayOpacity * 100).roundToInt()}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = JetBrainsMono,
                                )
                            }
                            Slider(
                                value = prefs.overlayOpacity,
                                onValueChange = onSetOverlayOpacity,
                                valueRange = 0.45f..1.0f,
                                modifier = Modifier.height(48.dp),
                            )
                        }

                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    if (ar) "مهلة الاستماع التلقائية (لتوفير البطارية)" else "Listen Timeout (Battery Saver)",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                                Text(
                                    "${prefs.listenTimeoutSeconds}s",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = JetBrainsMono,
                                )
                            }
                            Slider(
                                value = prefs.listenTimeoutSeconds.toFloat(),
                                onValueChange = { onSetListenTimeoutSeconds(it.roundToInt()) },
                                valueRange = 5f..30f,
                                modifier = Modifier.height(48.dp),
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
                                    if (ar) "تشغيل المساعد تلقائياً عند فتح التطبيق" else "Auto-start bubble on app launch",
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                Text(
                                    if (ar) "يعمل فقط بعد منح إذن الظهور فوق التطبيقات" else "Active only when overlay permission is granted",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = prefs.overlayAutoStart,
                                onCheckedChange = onSetOverlayAutoStart,
                                modifier = Modifier.testTag("lens_auto_start_switch"),
                            )
                        }
                    }
                }
            }
        }
    }
}
