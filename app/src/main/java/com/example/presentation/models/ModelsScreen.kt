package com.example.presentation.models

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.model.ModelCatalog
import com.example.core.model.ModelManager
import com.example.domain.model.AppLanguage
import com.example.domain.model.ModelInstallState
import com.example.domain.model.ModelStatus
import com.example.domain.model.TinyAsrModelSpec
import com.example.ui.components.UiStrings
import com.example.ui.theme.FinalizedGreen
import com.example.ui.theme.FinalizedGreenContainer
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.RecordingRed

@Composable
fun ModelsScreen(
    modelStatuses: Map<String, ModelStatus>,
    availableStorageBytes: Long,
    appLanguage: AppLanguage,
    strings: UiStrings,
    onDownload: (TinyAsrModelSpec) -> Unit,
    onPause: (TinyAsrModelSpec) -> Unit,
    onCancel: (TinyAsrModelSpec) -> Unit,
    onDelete: (TinyAsrModelSpec) -> Unit,
    modifier: Modifier = Modifier,
) {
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
            contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
        ) {
            item {
                Text(
                    text = strings.navModels,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Storage,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Column {
                                Text(
                                    text = "${strings.availableStorage}: ${ModelManager.formatBytes(availableStorageBytes)}",
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                Text(
                                    text = "${strings.pinnedRevision}: ${TinyAsrModelSpec.HF_MODEL_REVISION.take(10)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = JetBrainsMono,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    text = strings.coreModelsTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }

            items(ModelCatalog.auxiliaryModels, key = { it.id }) { spec ->
                ModelCard(
                    status = modelStatuses[spec.id] ?: ModelStatus(spec),
                    appLanguage = appLanguage,
                    strings = strings,
                    onDownload = { onDownload(spec) },
                    onPause = { onPause(spec) },
                    onCancel = { onCancel(spec) },
                    onDelete = { onDelete(spec) },
                )
            }

            item {
                Text(
                    text = strings.languagePacksTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }

            items(ModelCatalog.allLanguageModels, key = { it.id }) { spec ->
                ModelCard(
                    status = modelStatuses[spec.id] ?: ModelStatus(spec),
                    appLanguage = appLanguage,
                    strings = strings,
                    onDownload = { onDownload(spec) },
                    onPause = { onPause(spec) },
                    onCancel = { onCancel(spec) },
                    onDelete = { onDelete(spec) },
                )
            }
        }
    }
}

@Composable
private fun ModelCard(
    status: ModelStatus,
    appLanguage: AppLanguage,
    strings: UiStrings,
    onDownload: () -> Unit,
    onPause: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
) {
    val spec = status.spec
    val displayName = if (appLanguage == AppLanguage.ARABIC) spec.displayNameAr else spec.displayNameEn

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("model_card_${spec.id}"),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = displayName,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${spec.fileName} • ${ModelManager.formatBytes(spec.sizeBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = JetBrainsMono,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (status.installState == ModelInstallState.INSTALLED) {
                    Surface(
                        shape = RoundedCornerShape(100.dp),
                        color = FinalizedGreenContainer,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = strings.installed,
                                tint = FinalizedGreen,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = strings.installed,
                                style = MaterialTheme.typography.labelSmall,
                                color = FinalizedGreen,
                            )
                        }
                    }
                }
            }

            // SHA-256 fingerprint
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.VerifiedUser,
                    contentDescription = null,
                    tint = if (status.sha256Verified) FinalizedGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    text = "SHA-256: ${spec.sha256.take(16)}…",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = JetBrainsMono,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Active progress bar
            if (status.installState == ModelInstallState.DOWNLOADING ||
                status.installState == ModelInstallState.PAUSED ||
                status.installState == ModelInstallState.VERIFYING
            ) {
                val pct = (status.progress * 100f).toInt()
                LinearProgressIndicator(
                    progress = { status.progress },
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = when (status.installState) {
                            ModelInstallState.VERIFYING -> strings.verifying
                            ModelInstallState.PAUSED -> "${strings.pausedDownload} ($pct%)"
                            else -> "$pct% • ${ModelManager.formatBytes(status.downloadedBytes)} / ${ModelManager.formatBytes(spec.sizeBytes)}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = JetBrainsMono,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (status.installState == ModelInstallState.DOWNLOADING && status.speedBytesPerSec > 0L) {
                        Text(
                            text = "${ModelManager.formatBytes(status.speedBytesPerSec)}/s",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMono,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            status.errorMessage?.let { err ->
                Text(
                    text = err,
                    style = MaterialTheme.typography.bodySmall,
                    color = RecordingRed,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                when (status.installState) {
                    ModelInstallState.NOT_DOWNLOADED -> {
                        Button(
                            onClick = onDownload,
                            modifier = Modifier.testTag("download_model_${spec.id}"),
                        ) {
                            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(strings.download)
                        }
                    }

                    ModelInstallState.FAILED -> {
                        Button(
                            onClick = onDownload,
                            modifier = Modifier.testTag("retry_model_${spec.id}"),
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(strings.retry)
                        }
                    }

                    ModelInstallState.DOWNLOADING -> {
                        IconButton(onClick = onPause) {
                            Icon(Icons.Filled.Pause, contentDescription = strings.pause)
                        }
                        IconButton(onClick = onCancel) {
                            Icon(Icons.Filled.Close, contentDescription = strings.cancel)
                        }
                    }

                    ModelInstallState.PAUSED -> {
                        FilledTonalButton(onClick = onDownload) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(strings.resume)
                        }
                        IconButton(onClick = onCancel) {
                            Icon(Icons.Filled.Close, contentDescription = strings.cancel)
                        }
                    }

                    ModelInstallState.VERIFYING -> {
                        // Non-interruptible integrity check
                    }

                    ModelInstallState.INSTALLED -> {
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier.testTag("delete_model_${spec.id}"),
                        ) {
                            Icon(
                                Icons.Filled.Delete,
                                contentDescription = strings.delete,
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
        }
    }
}
