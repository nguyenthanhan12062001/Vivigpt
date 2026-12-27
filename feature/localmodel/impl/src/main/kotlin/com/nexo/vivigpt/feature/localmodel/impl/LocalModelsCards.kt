package com.nexo.vivigpt.feature.localmodel.impl

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nexo.vivigpt.core.designsystem.R
import com.nexo.vivigpt.core.designsystem.components.ViviGlassCard
import com.nexo.vivigpt.core.designsystem.theme.LocalViviGlass
import com.nexo.vivigpt.core.model.HuggingFaceModelCandidate
import com.nexo.vivigpt.core.model.LocalEngineSettings
import com.nexo.vivigpt.core.model.LocalModelDownloadState
import com.nexo.vivigpt.core.model.LocalModelSpec
import java.util.Locale
import kotlin.math.roundToInt

internal data class HardwareQuota(
    val usedGb: Float,
    val totalGb: Float,
) {
    val fraction: Float
        get() = if (totalGb <= 0f) 0f else (usedGb / totalGb).coerceIn(0f, 1f)
}

@Composable
internal fun QuotaMetricCard(
    icon: ImageVector,
    title: String,
    quota: HardwareQuota,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    ViviGlassCard(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(icon, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(18.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = String.format(Locale.US, "%.1f / %.1f GB", quota.usedGb, quota.totalGb),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onSurface,
            )
            LinearProgressIndicator(
                progress = { quota.fraction },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
internal fun PhaseTwoBanner() {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = scheme.secondaryContainer.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, scheme.secondary.copy(alpha = 0.3f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                imageVector = Icons.Outlined.Info,
                contentDescription = null,
                tint = scheme.secondary,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = stringResource(R.string.local_engine_runtime_notice),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurface,
            )
        }
    }
}

@Composable
internal fun HfCandidateCard(
    candidate: HuggingFaceModelCandidate,
    onAddAndDownload: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val sizeGb = if (candidate.sizeBytes > 0L) {
        String.format(Locale.US, "%.2f GB", candidate.sizeBytes / (1024f * 1024f * 1024f))
    } else {
        "GGUF"
    }
    ViviGlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("hf_candidate_${candidate.repoId.replace('/', '_')}"),
        shape = RoundedCornerShape(20.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = candidate.repoId,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${candidate.fileName} · $sizeGb · ↓${candidate.downloads}",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Button(
                onClick = onAddAndDownload,
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.size(4.dp))
                Text(
                    text = stringResource(R.string.local_hf_add_download),
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
internal fun LocalModelRowCard(
    spec: LocalModelSpec,
    cancelLabel: String,
    onToggleDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onRemove: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val glass = LocalViviGlass.current
    val statusText = when (spec.state) {
        LocalModelDownloadState.READY -> stringResource(R.string.local_status_ready)
        LocalModelDownloadState.DOWNLOADING -> stringResource(R.string.local_status_downloading, spec.speedMbPerSec)
        LocalModelDownloadState.PAUSED -> stringResource(R.string.local_status_paused)
        LocalModelDownloadState.NOT_DOWNLOADED -> stringResource(R.string.local_status_queued)
    }
    val statusTone = when (spec.state) {
        LocalModelDownloadState.READY -> glass.success
        LocalModelDownloadState.DOWNLOADING -> scheme.primary
        LocalModelDownloadState.PAUSED -> glass.warning
        LocalModelDownloadState.NOT_DOWNLOADED -> scheme.onSurfaceVariant
    }

    ViviGlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("local_model_card_${spec.id}"),
        shape = RoundedCornerShape(22.dp),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = spec.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${spec.quantId} · ${spec.sizeLabel} · ${spec.minRamGb}GB+ RAM",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                    if (spec.ggufVersion > 0) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(top = 2.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Verified,
                                contentDescription = null,
                                tint = glass.success,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = stringResource(
                                    R.string.local_gguf_verified,
                                    spec.ggufVersion,
                                    spec.architecture.ifBlank { "gguf" },
                                    spec.tensorCount,
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = glass.success,
                            )
                        }
                    }
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = statusTone.copy(alpha = 0.16f),
                ) {
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = statusTone,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            if (spec.state == LocalModelDownloadState.DOWNLOADING || spec.state == LocalModelDownloadState.PAUSED) {
                LinearProgressIndicator(
                    progress = { spec.downloadProgress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (spec.state == LocalModelDownloadState.DOWNLOADING || spec.state == LocalModelDownloadState.PAUSED) {
                    IconButton(
                        onClick = onCancelDownload,
                        modifier = Modifier.testTag("local_model_cancel_${spec.id}"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = cancelLabel,
                            tint = scheme.onSurfaceVariant,
                        )
                    }
                }
                if (spec.state != LocalModelDownloadState.READY) {
                    IconButton(
                        onClick = onToggleDownload,
                        modifier = Modifier.testTag("local_model_toggle_${spec.id}"),
                    ) {
                        Icon(
                            imageVector = if (spec.state == LocalModelDownloadState.DOWNLOADING) {
                                Icons.Outlined.Pause
                            } else {
                                Icons.Outlined.Download
                            },
                            contentDescription = statusText,
                            tint = scheme.primary,
                        )
                    }
                }
                if (spec.localFilePath != null || spec.state == LocalModelDownloadState.READY) {
                    IconButton(
                        onClick = onRemove,
                        modifier = Modifier.testTag("local_model_remove_${spec.id}"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = stringResource(R.string.memory_delete),
                            tint = scheme.error,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun EngineParametersCard(
    settings: LocalEngineSettings,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onChange: (LocalEngineSettings) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    ViviGlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("local_params_card"),
        shape = RoundedCornerShape(22.dp),
        onClick = onToggleExpand,
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Outlined.Tune, contentDescription = null, tint = scheme.primary)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.local_model_settings),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = stringResource(R.string.local_model_settings_sub),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    contentDescription = null,
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.4f))
                    Text(
                        text = stringResource(R.string.local_context_length, settings.contextLength),
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Slider(
                        value = settings.contextLength.toFloat(),
                        onValueChange = { raw ->
                            val snapped = ((raw / 1024f).roundToInt() * 1024).coerceIn(1024, 16384)
                            onChange(settings.copy(contextLength = snapped))
                        },
                        valueRange = 1024f..16384f,
                        steps = 14,
                    )
                    Text(
                        text = stringResource(R.string.local_cpu_threads, settings.cpuThreads),
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Slider(
                        value = settings.cpuThreads.toFloat(),
                        onValueChange = { onChange(settings.copy(cpuThreads = it.roundToInt().coerceIn(1, 12))) },
                        valueRange = 1f..12f,
                        steps = 10,
                    )
                    Text(
                        text = stringResource(R.string.local_max_tokens, settings.maxOutputTokens),
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Slider(
                        value = settings.maxOutputTokens.toFloat(),
                        onValueChange = { raw ->
                            val snapped = ((raw / 256f).roundToInt() * 256).coerceIn(256, 4096)
                            onChange(settings.copy(maxOutputTokens = snapped))
                        },
                        valueRange = 256f..4096f,
                        steps = 14,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.local_prefer_vulkan),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Switch(
                            checked = settings.preferGpuVulkan,
                            onCheckedChange = { onChange(settings.copy(preferGpuVulkan = it)) },
                        )
                    }
                }
            }
        }
    }
}
