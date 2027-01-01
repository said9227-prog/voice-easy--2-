package com.example.presentation.apps

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.domain.model.AppLanguage
import java.util.Locale

private data class LaunchableApp(
    val label: String,
    val packageName: String,
)

@Composable
fun AppsScreen(
    appLanguage: AppLanguage,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val ar = appLanguage == AppLanguage.ARABIC
    val apps = remember(context) {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        @Suppress("DEPRECATION")
        context.packageManager.queryIntentActivities(intent, 0)
            .distinctBy { it.activityInfo.packageName }
            .map {
                LaunchableApp(
                    label = it.loadLabel(context.packageManager).toString(),
                    packageName = it.activityInfo.packageName,
                )
            }
            .sortedBy { it.label.lowercase(Locale.ROOT) }
    }
    var query by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<LaunchableApp?>(null) }
    var openPhrase by remember { mutableStateOf("") }
    var closePhrase by remember { mutableStateOf("") }

    val filtered = apps.filter {
        query.isBlank() ||
            it.label.contains(query, ignoreCase = true) ||
            it.packageName.contains(query, ignoreCase = true)
    }

    Column(
        modifier = modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = if (ar) "تطبيقات الهاتف" else "Phone applications",
            style = MaterialTheme.typography.headlineSmall,
        )
        Text(
            text = if (ar) "${apps.size} تطبيقاً قابلاً للتشغيل" else "${apps.size} launchable apps",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text(if (ar) "ابحث عن تطبيق أو اسم الحزمة" else "Search app or package") },
        )
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(filtered, key = { it.packageName }) { app ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(app.label, style = MaterialTheme.typography.titleMedium)
                        Text(
                            app.packageName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = {
                                val launch = context.packageManager.getLaunchIntentForPackage(app.packageName)
                                if (launch == null) {
                                    onMessage(if (ar) "لا يوجد مدخل تشغيل لهذا التطبيق." else "No launch activity found.")
                                } else {
                                    runCatching {
                                        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        context.startActivity(launch)
                                    }.onSuccess {
                                        onMessage(if (ar) "تم فتح ${app.label}" else "Opened ${app.label}")
                                    }.onFailure {
                                        onMessage(it.message ?: if (ar) "تعذر فتح التطبيق." else "Could not open app.")
                                    }
                                }
                            }) {
                                Text(if (ar) "فتح" else "Open")
                            }
                            TextButton(onClick = {
                                val prefs = context.getSharedPreferences("custom_app_voice_commands", Context.MODE_PRIVATE)
                                openPhrase = prefs.getString("open:${app.packageName}", "").orEmpty()
                                closePhrase = prefs.getString("close:${app.packageName}", "").orEmpty()
                                selected = app
                            }) {
                                Text(if (ar) "تخصيص الأوامر" else "Voice commands")
                            }
                            TextButton(onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                                            .setData(android.net.Uri.parse("package:${app.packageName}"))
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                    )
                                }.onFailure {
                                    onMessage(it.message ?: if (ar) "تعذر فتح معلومات التطبيق." else "Could not open app info.")
                                }
                            }) {
                                Text(if (ar) "معلومات" else "Info")
                            }
                        }
                    }
                }
            }
        }
    }

    selected?.let { app ->
        AlertDialog(
            onDismissRequest = { selected = null },
            title = { Text(if (ar) "أوامر صوتية — ${app.label}" else "Voice commands — ${app.label}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = openPhrase,
                        onValueChange = { openPhrase = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text(if (ar) "عبارة تشغيل التطبيق" else "Open phrase") },
                        placeholder = { Text(if (ar) "مثال: افتح الواتس" else "Example: open WhatsApp") },
                    )
                    OutlinedTextField(
                        value = closePhrase,
                        onValueChange = { closePhrase = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text(if (ar) "عبارة الإغلاق" else "Close phrase") },
                        placeholder = { Text(if (ar) "مثال: أغلق الواتس" else "Example: close WhatsApp") },
                    )
                    Text(
                        if (ar) "اترك الحقل فارغاً لإزالة عبارته. أمر الإغلاق يفتح معلومات التطبيق لأن Android لا يسمح بفرض إيقاف تطبيق آخر مباشرة."
                        else "Leave a field empty to remove its phrase. Close opens Android app info; third-party apps cannot force-stop another app.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val prefs = context.getSharedPreferences("custom_app_voice_commands", Context.MODE_PRIVATE)
                    prefs.edit().apply {
                        if (openPhrase.isBlank()) remove("open:${app.packageName}")
                        else putString("open:${app.packageName}", openPhrase.trim())
                        if (closePhrase.isBlank()) remove("close:${app.packageName}")
                        else putString("close:${app.packageName}", closePhrase.trim())
                    }.apply()
                    selected = null
                    onMessage(if (ar) "تم حفظ أوامر ${app.label}" else "Saved commands for ${app.label}")
                }) { Text(if (ar) "حفظ" else "Save") }
            },
            dismissButton = {
                TextButton(onClick = { selected = null }) {
                    Text(if (ar) "إلغاء" else "Cancel")
                }
            },
        )
    }
}
