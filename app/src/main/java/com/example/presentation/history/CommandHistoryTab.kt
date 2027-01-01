package com.example.presentation.history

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
fun CommandHistoryTab(
    logs: List<CommandLogEntity>,
    appLanguage: AppLanguage,
    onReplayCommand: (String) -> Unit,
    onDeleteLog: (Long) -> Unit,
    onClearAllLogs: () -> Unit,
    headerContent: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val ar = appLanguage == AppLanguage.ARABIC
    var query by remember { mutableStateOf("") }
    var showClearDialog by remember { mutableStateOf(false) }
    val dateFormatter = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US) }

    val filtered = remember(logs, query) {
        val q = query.trim()
        if (q.isEmpty()) logs
        else logs.filter {
            it.rawUtterance.contains(q, ignoreCase = true) ||
                it.understoodAction.contains(q, ignoreCase = true) ||
                it.resultMessage.contains(q, ignoreCase = true) ||
                it.category.contains(q, ignoreCase = true)
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text(if (ar) "مسح سجل الأوامر؟" else "Clear command history?") },
            text = {
                Text(
                    if (ar) "سيتم حذف جميع الأوامر المنفذة من السجل المحلي نهائياً."
                    else "All executed command logs will be permanently deleted.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearDialog = false
                        onClearAllLogs()
                    },
                    modifier = Modifier.testTag("confirm_clear_cmd_logs_button"),
                ) {
                    Text(if (ar) "مسح الكل" else "Clear All", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text(if (ar) "إلغاء" else "Cancel")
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
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = if (ar) "سجل الأوامر" else "Command History",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (logs.isNotEmpty()) {
                    IconButton(
                        onClick = { showClearDialog = true },
                        modifier = Modifier.testTag("clear_all_cmd_logs_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteSweep,
                            contentDescription = if (ar) "مسح سجل الأوامر" else "Clear command history",
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }

            headerContent?.invoke()

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(if (ar) "ابحث في سجل الأوامر..." else "Search command logs...") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cmd_history_search_input"),
            )

            if (filtered.isEmpty()) {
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
                            imageVector = Icons.Filled.History,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
                            modifier = Modifier.size(52.dp),
                        )
                        Text(
                            text = if (ar) "لا توجد أوامر مسجلة بعد" else "No command logs yet",
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = if (ar) "نفّذ أمراً من المساعد أو العدسة العائمة ليظهر هنا." else "Run a command from Assistant or Floating Bubble to see it here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 16.dp),
                ) {
                    items(filtered, key = { it.id }) { log ->
                        CommandLogCard(
                            log = log,
                            ar = ar,
                            dateText = dateFormatter.format(Date(log.timestamp)),
                            onReplay = { onReplayCommand(log.rawUtterance) },
                            onDelete = { onDeleteLog(log.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CommandLogCard(
    log: CommandLogEntity,
    ar: Boolean,
    dateText: String,
    onReplay: () -> Unit,
    onDelete: () -> Unit,
) {
    val (statusLabel, statusColor, statusIcon) = when (log.status) {
        CommandExecutionStatus.EXECUTED.name ->
            Triple(if (ar) "نُفّذ" else "Executed", FinalizedGreen, Icons.Filled.CheckCircle)
        CommandExecutionStatus.NEEDS_CONFIRMATION.name ->
            Triple(if (ar) "يحتاج تأكيد" else "Confirm", PartialAmber, Icons.Filled.Security)
        CommandExecutionStatus.INFO.name ->
            Triple(if (ar) "معلومة" else "Info", MaterialTheme.colorScheme.primary, Icons.Filled.Info)
        CommandExecutionStatus.UNRECOGNIZED.name ->
            Triple(if (ar) "غير مفهوم" else "Unknown", MaterialTheme.colorScheme.error, Icons.Filled.ErrorOutline)
        else ->
            Triple(if (ar) "فشل" else "Failed", MaterialTheme.colorScheme.error, Icons.Filled.ErrorOutline)
    }

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = log.rawUtterance,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    shape = RoundedCornerShape(100.dp),
                    color = statusColor.copy(alpha = 0.14f),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = statusIcon,
                            contentDescription = statusLabel,
                            tint = statusColor,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = statusLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = statusColor,
                        )
                    }
                }
            }

            Text(
                text = "${log.understoodAction} • ${log.resultMessage}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = dateText,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = JetBrainsMono,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row {
                    IconButton(onClick = onReplay) {
                        Icon(
                            imageVector = Icons.Filled.Replay,
                            contentDescription = if (ar) "إعادة تنفيذ" else "Re-run",
                        )
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Filled.Delete,
                            contentDescription = if (ar) "حذف" else "Delete",
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }
    }
}
