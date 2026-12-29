package com.example.ui.vault

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FolderCopy
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ModelPresets
import com.example.data.model.TrainingStatus
import com.example.ui.components.LabMetricReadout
import com.example.ui.components.LabSurfaceCard
import com.example.ui.components.LabTagChip
import com.example.ui.theme.AILabTheme
import com.example.ui.theme.LabMonoLabel
import kotlin.math.max
import kotlin.math.min

@Composable
fun ModelVaultScreen(
    uiState: ModelVaultUiState,
    onRefreshStorage: () -> Unit,
    onOpenInference: (String) -> Unit,
    onResumeTraining: (String) -> Unit,
    onToggleCompare: (String) -> Unit,
    onAutoCompare: () -> Unit,
    onClearCompare: () -> Unit,
    onRequestDelete: (VaultModelItem) -> Unit,
    onConfirmDelete: () -> Unit,
    onDismissDelete: () -> Unit,
    onDismissBanner: () -> Unit,
    onNavigateToStudio: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val labColors = AILabTheme.labColors
    val comparePalette = listOf(
        labColors.chartPrimary,
        labColors.chartSecondary,
        labColors.chartAccent,
        labColors.danger,
    )

    LaunchedEffect(uiState.items.size) {
        onRefreshStorage()
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("model_vault_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.FolderCopy,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.vault_title),
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                    LabTagChip(
                        text = "${uiState.items.size} 个模型 · ${ModelPresets.formatByteSize(uiState.totalStorageBytes)}",
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
                Text(
                    text = "纯设备本地离线归档 · 支持多模型 Loss 曲线叠加对比、断点续训与离线自回归推理测试",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        uiState.statusBanner?.let { banner ->
            item {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = banner,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = onDismissBanner) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "关闭提示",
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }

        if (uiState.items.isEmpty()) {
            item {
                LabSurfaceCard {
                    Image(
                        painter = painterResource(id = R.drawable.img_vault_empty_1798362493371),
                        contentDescription = stringResource(R.string.vault_empty_title),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(4f / 3f)
                            .clip(MaterialTheme.shapes.medium),
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = stringResource(R.string.vault_empty_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.vault_empty_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = onNavigateToStudio,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("vault_go_studio_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.vault_go_studio))
                    }
                }
            }
        } else {
            item {
                MultiExperimentComparisonCard(
                    allItems = uiState.items,
                    comparedItems = uiState.comparedItems,
                    palette = comparePalette,
                    onAutoCompare = onAutoCompare,
                    onClearCompare = onClearCompare,
                )
            }

            items(uiState.items, key = { it.entity.id }) { item ->
                val compareIdx = uiState.comparedItems.indexOfFirst { it.entity.id == item.entity.id }
                val compareColor = if (compareIdx >= 0) comparePalette[compareIdx % comparePalette.size] else null

                SavedModelArchiveCard(
                    item = item,
                    compareColor = compareColor,
                    onOpenInference = { onOpenInference(item.entity.id) },
                    onResumeTraining = { onResumeTraining(item.entity.id) },
                    onToggleCompare = { onToggleCompare(item.entity.id) },
                    onDelete = { onRequestDelete(item) },
                )
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }

    uiState.pendingDelete?.let { exp ->
        AlertDialog(
            onDismissRequest = onDismissDelete,
            title = { Text("删除本地模型权重？") },
            text = {
                Text("将永久删除实验「${exp.name}」的训练记录以及本地二进制 .bin 权重文件，操作不可撤销。")
            },
            confirmButton = {
                Button(
                    onClick = onConfirmDelete,
                    modifier = Modifier.testTag("vault_confirm_delete_button"),
                ) {
                    Text("确认删除")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissDelete) {
                    Text("取消")
                }
            },
        )
    }
}

@Composable
private fun MultiExperimentComparisonCard(
    allItems: List<VaultModelItem>,
    comparedItems: List<VaultModelItem>,
    palette: List<Color>,
    onAutoCompare: () -> Unit,
    onClearCompare: () -> Unit,
) {
    val labColors = AILabTheme.labColors
    LabSurfaceCard(
        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.3f),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ShowChart,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "多实验 Loss 曲线叠加对比",
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            if (comparedItems.isEmpty() && allItems.any { it.lossPoints.size >= 2 }) {
                TextButton(
                    onClick = onAutoCompare,
                    modifier = Modifier.testTag("vault_auto_compare_button"),
                ) {
                    Text("一键对比")
                }
            } else if (comparedItems.isNotEmpty()) {
                TextButton(
                    onClick = onClearCompare,
                    modifier = Modifier.testTag("vault_clear_compare_button"),
                ) {
                    Text("清空 (${comparedItems.size}/4)")
                }
            }
        }

        if (comparedItems.isEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "点击下方任意模型卡片中的「对比曲线」按钮，即可将最多 4 个不同架构或语料配比的模型 Loss 曲线绘制在同一坐标系中进行对比。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Spacer(modifier = Modifier.height(10.dp))

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                comparedItems.forEachIndexed { idx, item ->
                    val color = palette[idx % palette.size]
                    val finalLoss = item.lossPoints.lastOrNull()?.smoothedLoss ?: item.entity.currentLoss
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(color),
                            )
                            Text(
                                text = "${item.entity.name} (${ModelPresets.formatParamCount(item.entity.totalParams)})",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                        Text(
                            text = "Step ${item.entity.completedSteps} · Loss ${String.format("%.3f", finalLoss)}",
                            style = LabMonoLabel,
                            color = color,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            val allPoints = comparedItems.flatMap { it.lossPoints }
            if (allPoints.size >= 2) {
                val maxStep = allPoints.maxOf { it.step }.coerceAtLeast(1)
                var minLoss = Float.MAX_VALUE
                var maxLoss = Float.MIN_VALUE
                for (p in allPoints) {
                    minLoss = min(minLoss, p.smoothedLoss)
                    maxLoss = max(maxLoss, p.smoothedLoss)
                }
                val pad = ((maxLoss - minLoss) * 0.12f).coerceAtLeast(0.15f)
                val yMin = (minLoss - pad).coerceAtLeast(0f)
                val yMax = maxLoss + pad

                val gridColor = labColors.chartGrid
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = labColors.codeSurface,
                    border = BorderStroke(1.dp, labColors.cardBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Loss 上限 ${String.format("%.2f", yMax)}",
                                style = LabMonoLabel,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "横轴 0 -> $maxStep 步",
                                style = LabMonoLabel,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(165.dp)
                                .testTag("vault_compare_chart"),
                        ) {
                            val w = size.width
                            val h = size.height
                            val padX = 6.dp.toPx()
                            val padY = 6.dp.toPx()
                            val plotW = (w - padX * 2f).coerceAtLeast(1f)
                            val plotH = (h - padY * 2f).coerceAtLeast(1f)

                            for (g in 0..3) {
                                val gy = padY + plotH * (g / 3f)
                                drawLine(
                                    color = gridColor,
                                    start = Offset(padX, gy),
                                    end = Offset(padX + plotW, gy),
                                    strokeWidth = 1.dp.toPx(),
                                )
                            }

                            comparedItems.forEachIndexed { idx, item ->
                                val pts = item.lossPoints
                                if (pts.size < 2) return@forEachIndexed
                                val color = palette[idx % palette.size]
                                val path = Path()
                                pts.forEachIndexed { pIdx, pt ->
                                    val x = padX + (pt.step.toFloat() / maxStep.toFloat()).coerceIn(0f, 1f) * plotW
                                    val normY = ((pt.smoothedLoss - yMin) / (yMax - yMin).coerceAtLeast(1e-4f)).coerceIn(0f, 1f)
                                    val y = padY + plotH * (1f - normY)
                                    if (pIdx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                                }
                                drawPath(
                                    path = path,
                                    color = color,
                                    style = Stroke(
                                        width = 2.5.dp.toPx(),
                                        cap = StrokeCap.Round,
                                        join = StrokeJoin.Round,
                                    ),
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Loss 下限 ${String.format("%.2f", yMin)}",
                            style = LabMonoLabel,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SavedModelArchiveCard(
    item: VaultModelItem,
    compareColor: Color?,
    onOpenInference: () -> Unit,
    onResumeTraining: () -> Unit,
    onToggleCompare: () -> Unit,
    onDelete: () -> Unit,
) {
    val labColors = AILabTheme.labColors
    val exp = item.entity
    val statusColor = when (item.status) {
        TrainingStatus.COMPLETED -> labColors.positive
        TrainingStatus.TRAINING -> MaterialTheme.colorScheme.primary
        TrainingStatus.PAUSED -> labColors.warning
        TrainingStatus.IDLE -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val statusLabel = when (item.status) {
        TrainingStatus.COMPLETED -> "已归档"
        TrainingStatus.TRAINING -> "训练中"
        TrainingStatus.PAUSED -> "已暂停"
        TrainingStatus.IDLE -> "未开始"
    }

    LabSurfaceCard(
        borderColor = compareColor ?: labColors.cardBorder,
        modifier = Modifier.testTag("vault_model_card_${exp.id}"),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = exp.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    LabTagChip(
                        text = statusLabel,
                        containerColor = statusColor.copy(alpha = 0.14f),
                        contentColor = statusColor,
                    )
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "d=${exp.dModel} · L=${exp.nLayers} · H=${exp.nHeads} · ctx=${exp.contextLen} · vocab=${exp.vocabSize}",
                    style = LabMonoLabel,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("vault_delete_btn_${exp.id}"),
            ) {
                Icon(
                    imageVector = Icons.Filled.DeleteOutline,
                    contentDescription = "删除 ${exp.name}",
                    tint = labColors.danger,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "语料配比：${exp.corpusMixSummary.ifBlank { exp.corpusTitle }}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            LabMetricReadout(
                label = "参数规模",
                value = ModelPresets.formatParamCount(exp.totalParams),
            )
            LabMetricReadout(
                label = "训练步数",
                value = "${exp.completedSteps}/${exp.targetSteps}",
            )
            LabMetricReadout(
                label = "Train / Val",
                value = if (exp.currentValLoss > 0f) {
                    String.format("%.2f / %.2f", exp.currentLoss, exp.currentValLoss)
                } else {
                    String.format("%.3f", exp.currentLoss)
                },
            )
            LabMetricReadout(
                label = ".bin 体积",
                value = ModelPresets.formatByteSize(item.fileSizeBytes),
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = onOpenInference,
                enabled = exp.weightFilePath.isNotBlank() && exp.vocabJson.isNotBlank(),
                modifier = Modifier
                    .weight(1.2f)
                    .testTag("vault_infer_btn_${exp.id}"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Chat,
                    contentDescription = null,
                    modifier = Modifier.size(17.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("离线推理测试")
            }

            OutlinedButton(
                onClick = onResumeTraining,
                enabled = exp.weightFilePath.isNotBlank(),
                modifier = Modifier
                    .weight(1f)
                    .testTag("vault_resume_btn_${exp.id}"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Replay,
                    contentDescription = null,
                    modifier = Modifier.size(17.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("断点续训")
            }
        }

        if (item.lossPoints.size >= 2) {
            Spacer(modifier = Modifier.height(6.dp))
            FilterChip(
                selected = item.isCompared,
                onClick = onToggleCompare,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ShowChart,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                },
                label = {
                    Text(if (item.isCompared) "已加入上方 Loss 对比" else "加入 Loss 曲线对比")
                },
                modifier = Modifier.testTag("vault_compare_chip_${exp.id}"),
            )
        }
    }
}
