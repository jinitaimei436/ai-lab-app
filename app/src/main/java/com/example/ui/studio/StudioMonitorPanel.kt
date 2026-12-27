package com.example.ui.studio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.ModelPresets
import com.example.data.model.TrainingStatus
import com.example.data.model.formatDurationMillis
import com.example.ui.components.LabMetricReadout
import com.example.ui.components.LabSurfaceCard
import com.example.ui.components.LabTagChip
import com.example.ui.theme.AILabTheme
import com.example.ui.theme.LabMonoLabel

@Composable
fun StudioMonitorPanel(
    monitor: TrainingMonitorState,
    keepScreenOn: Boolean,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStopAndSave: () -> Unit,
    onGoConfigure: () -> Unit,
    onOpenVault: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val labColors = AILabTheme.labColors
    val view = LocalView.current

    // Keep device awake during active 30-60 min training sessions when enabled
    DisposableEffect(monitor.status, keepScreenOn) {
        val shouldKeep = monitor.status == TrainingStatus.TRAINING && keepScreenOn
        view.keepScreenOn = shouldKeep
        onDispose {
            view.keepScreenOn = false
        }
    }

    if (monitor.status == TrainingStatus.IDLE && !monitor.isPreparing) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            LabSurfaceCard {
                Text(
                    text = "实时训练监控台已就绪",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "请先在「配置与语料混合」页选择或导入语料文件并设定 1M–2M 模型架构，点击启动后将在此实时绘制 Train / Val Loss 曲线、各层梯度与模型成长试写。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = onGoConfigure,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("monitor_go_config_button"),
                ) {
                    Icon(Icons.Filled.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("前往配置模型与语料")
                }
            }
        }
        return
    }

    val statusColor = when (monitor.status) {
        TrainingStatus.TRAINING -> labColors.chartAccent
        TrainingStatus.COMPLETED -> labColors.positive
        TrainingStatus.PAUSED -> MaterialTheme.colorScheme.primary
        TrainingStatus.IDLE -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("studio_monitor_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Live Status & Progress Header Card
        item {
            LabSurfaceCard(
                borderColor = statusColor.copy(alpha = 0.45f),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = monitor.activeExperimentName.ifBlank { "微型 GPT 训练任务" },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (monitor.mixSummary.isNotBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = monitor.mixSummary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    LabTagChip(
                        text = if (monitor.isPreparing) "初始化中" else monitor.status.label,
                        containerColor = statusColor.copy(alpha = 0.16f),
                        contentColor = statusColor,
                    )
                }

                if (monitor.isPreparing) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                        Text(
                            text = monitor.statusBanner ?: "正在准备语料与初始化权重...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Step ${monitor.completedSteps} / ${monitor.targetSteps}",
                            style = LabMonoLabel,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = "${(monitor.progressFraction * 100f).toInt()}%  ·  Epoch ${String.format("%.2f", monitor.epochsProcessed)}",
                            style = LabMonoLabel,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { monitor.progressFraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = statusColor,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    )

                    monitor.statusBanner?.let { banner ->
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = banner,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Primary Telemetry KPI Grid (2 rows x 3 cols)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        LabMetricReadout(
                            label = "Train Loss",
                            value = if (monitor.completedSteps > 0) String.format("%.3f", monitor.smoothedTrainLoss) else "--",
                            accentColor = labColors.chartPrimary,
                            large = true,
                        )
                        LabMetricReadout(
                            label = "Val Loss",
                            value = if (monitor.currentValLoss > 0f) String.format("%.3f", monitor.currentValLoss) else "--",
                            accentColor = labColors.chartAccent,
                            large = true,
                        )
                        LabMetricReadout(
                            label = "困惑度 PPL",
                            value = if (monitor.perplexity > 0f) String.format("%.1f", monitor.perplexity) else "--",
                            large = true,
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        LabMetricReadout(
                            label = "速度",
                            value = String.format("%.0f tok/s", monitor.tokensPerSec),
                        )
                        LabMetricReadout(
                            label = "已耗时",
                            value = formatDurationMillis(monitor.elapsedMillis),
                        )
                        LabMetricReadout(
                            label = "预计剩余",
                            value = if (monitor.estimatedRemainingMillis > 0L) {
                                formatDurationMillis(monitor.estimatedRemainingMillis)
                            } else {
                                "--"
                            },
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Action Buttons Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        when (monitor.status) {
                            TrainingStatus.TRAINING -> {
                                Button(
                                    onClick = onPause,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("monitor_pause_button"),
                                ) {
                                    Icon(Icons.Filled.Pause, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("暂停并存断点")
                                }
                                OutlinedButton(
                                    onClick = onStopAndSave,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("monitor_stop_save_button"),
                                ) {
                                    Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("结束并归档")
                                }
                            }
                            TrainingStatus.PAUSED -> {
                                Button(
                                    onClick = onResume,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("monitor_resume_button"),
                                ) {
                                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("继续断点续训")
                                }
                                OutlinedButton(
                                    onClick = onStopAndSave,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("monitor_finish_button"),
                                ) {
                                    Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("归档模型")
                                }
                            }
                            TrainingStatus.COMPLETED -> {
                                Button(
                                    onClick = onOpenVault,
                                    modifier = Modifier
                                        .weight(1.2f)
                                        .testTag("monitor_open_vault_button"),
                                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                                ) {
                                    Text("前往档案库查看")
                                }
                                OutlinedButton(
                                    onClick = onResume,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("monitor_extend_steps_button"),
                                ) {
                                    Text("加训 +200步")
                                }
                            }
                            TrainingStatus.IDLE -> Unit
                        }
                    }
                }
            }
        }

        // Train & Val Loss Dual Curve Chart
        if (!monitor.isPreparing) {
            item {
                LabSurfaceCard {
                    TrainValLossChartCanvas(
                        lossHistory = monitor.lossHistory,
                        valLossHistory = monitor.valLossHistory,
                    )
                    if (monitor.totalParams > 0L) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "参数规模 ${ModelPresets.formatParamCount(monitor.totalParams)} · 词表 ${monitor.vocabSize} · 当前 LR ${String.format("%.5f", monitor.effectiveLr)}",
                            style = LabMonoLabel,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Per-Layer Gradient Norm Telemetry
            item {
                LayerGradNormChart(
                    layerGradNorms = monitor.layerGradNorms,
                    globalGradNorm = monitor.globalGradNorm,
                )
            }

            // Live Model Growth Snapshots ("模型成长日记")
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.AutoStories,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "模型成长日记（各阶段即时试写）",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    LabTagChip(
                        text = "${monitor.snapshots.size} 条快照",
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            items(monitor.snapshots.reversed(), key = { "${it.step}_${it.sampleText.hashCode()}" }) { snap ->
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, labColors.cardBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            LabTagChip(
                                text = if (snap.step == 0) "Step 0 · 随机初始化" else "Step ${snap.step}",
                                containerColor = if (snap.step == 0) {
                                    MaterialTheme.colorScheme.surfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.primaryContainer
                                },
                                contentColor = if (snap.step == 0) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                },
                            )
                            if (snap.step > 0) {
                                Text(
                                    text = String.format("Loss %.3f", snap.loss),
                                    style = LabMonoLabel,
                                    color = labColors.positive,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = snap.sampleText.replace("\n", " / "),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}
