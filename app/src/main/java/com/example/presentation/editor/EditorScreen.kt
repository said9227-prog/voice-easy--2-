package com.example.presentation.editor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.example.core.nativeengine.TinyAsrEventParser
import com.example.domain.model.TranscriptionItem
import com.example.ui.components.UiStrings
import com.example.ui.theme.JetBrainsMono

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(
    item: TranscriptionItem,
    strings: UiStrings,
    onBack: () -> Unit,
    onSave: (TranscriptionItem) -> Unit,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
    onDelete: (TranscriptionItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)

    @Suppress("DEPRECATION")
    val clipboardManager = LocalClipboardManager.current

    var title by remember(item.id) { mutableStateOf(item.title) }
    var fieldValue by remember(item.id) {
        mutableStateOf(TextFieldValue(item.text, TextRange(item.text.length)))
    }
    val undoStack = remember(item.id) { mutableStateListOf<String>() }
    var showDeleteDialog by remember { mutableStateOf(false) }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text(strings.deleteConfirmTitle) },
            text = { Text(strings.deleteConfirmBody) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        onDelete(item)
                    },
                ) {
                    Text(strings.delete, color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text(strings.dismiss)
                }
            },
        )
    }

    Column(modifier = modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(strings.editMode, style = MaterialTheme.typography.titleMedium) },
            navigationIcon = {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("editor_back_button"),
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.dismiss)
                }
            },
            actions = {
                IconButton(
                    onClick = {
                        onSave(item.copy(title = title.trim().ifEmpty { item.title }, text = fieldValue.text))
                    },
                    modifier = Modifier.testTag("editor_save_button"),
                ) {
                    Icon(Icons.Filled.Save, contentDescription = strings.save)
                }
                IconButton(onClick = { showDeleteDialog = true }) {
                    Icon(
                        Icons.Filled.Delete,
                        contentDescription = strings.delete,
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
            },
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .weight(1f),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(strings.titleLabel) },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("editor_title_input"),
                )

                OutlinedTextField(
                    value = fieldValue,
                    onValueChange = { updated ->
                        if (updated.text != fieldValue.text) {
                            undoStack.add(fieldValue.text)
                            if (undoStack.size > 20) undoStack.removeAt(0)
                        }
                        fieldValue = updated
                    },
                    textStyle = MaterialTheme.typography.bodyLarge,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .testTag("editor_body_input"),
                )

                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row {
                            IconButton(
                                onClick = {
                                    if (undoStack.isNotEmpty()) {
                                        val prev = undoStack.removeAt(undoStack.lastIndex)
                                        fieldValue = TextFieldValue(prev, TextRange(prev.length))
                                    }
                                },
                                enabled = undoStack.isNotEmpty(),
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = strings.undo)
                            }
                            IconButton(
                                onClick = {
                                    fieldValue = fieldValue.copy(
                                        selection = TextRange(0, fieldValue.text.length),
                                    )
                                },
                            ) {
                                Icon(Icons.Filled.SelectAll, contentDescription = strings.selectAll)
                            }
                            IconButton(onClick = { onCopy(fieldValue.text) }) {
                                Icon(Icons.Filled.ContentCopy, contentDescription = strings.copy)
                            }
                            IconButton(
                                onClick = {
                                    val pasted = clipboardManager.getText()?.text.orEmpty()
                                    if (pasted.isNotEmpty()) {
                                        undoStack.add(fieldValue.text)
                                        val merged = fieldValue.text + pasted
                                        fieldValue = TextFieldValue(merged, TextRange(merged.length))
                                    }
                                },
                            ) {
                                Icon(Icons.Filled.ContentPaste, contentDescription = strings.paste)
                            }
                            IconButton(onClick = { onShare(fieldValue.text) }) {
                                Icon(Icons.Filled.Share, contentDescription = strings.share)
                            }
                        }

                        Text(
                            text = "${TinyAsrEventParser.wordCount(fieldValue.text)} ${strings.wordsUnit}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMono,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(end = 8.dp),
                        )
                    }
                }
            }
        }
    }
}
