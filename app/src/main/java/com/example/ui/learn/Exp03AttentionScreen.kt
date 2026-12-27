package com.example.ui.learn

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.LabCurriculum
import com.example.engine.learn.AttentionHeadRole
import com.example.engine.learn.AttentionLabEngine
import com.example.ui.components.LabSurfaceCard
import com.example.ui.components.LabTagChip
import com.example.ui.theme.AILabTheme
import com.example.ui.theme.LabMonoLabel
import kotlin.math.abs

@Composable
fun Exp03AttentionScreen(
    uiState: Exp03UiState,
    completed: Boolean,
    onSelectPreset: (Int) -> Unit,
    onSelectQuery: (Int) -> Unit,
    onSelectHead: (AttentionHeadRole) -> Unit,
    onToggleCausalMask: (Boolean) -> Unit,
    onMarkCompleted: () -> Unit,
    onGoNext: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val lesson = LabCurriculum.lessons[2]
    val labColors = AILabTheme.labColors
    val tokens = uiState.computation.tokens
    val queryIdx = uiState.selectedQueryIndex.coerceIn(0, (tokens.size - 1).coerceAtLeast(0))
    val activeRowWeights = uiState.computation.weights.getOrNull(queryIdx) ?: FloatArray(tokens.size)

    val topAttended = activeRowWeights.indices
        .map { keyIdx -> keyIdx to activeRowWeights[keyIdx] }
        .filter { it.second > 0.001f }
        .sortedByDescending { it.second }
        .take(4)

    Column(modifier = modifier.fillMaxSize()) {
        ExperimentTopBar(
            code = lesson.code,
            title = lesson.title,
            completed = completed,
            onBack = onBack,
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("exp03_scroll_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                ConceptInsightCard(
                    tag = "Self-Attention",
                    title = "词与词之间如何通过“注意力”对话？",
                    explanation = "每个字同时扮演 Query（我要找什么线索）与 Key（我能提供什么信息）。通过点积相似度加 Softmax，模型给上文每个字分配 0%~100% 的关注权重；在 GPT 等生成式模型中，还会加上因果掩码（Causal Mask）屏蔽未来的字，防止训练时“偷看答案”。",
                    formula = "Attention(Q, K, V) = softmax( (Q · Kᵀ) / √d_k + Mask ) · V",
                )
            }

            // Sentence & Head & Causal Mask Controls
            item {
                LabSurfaceCard {
                    Text(
                        text = "选择实验句子",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AttentionLabEngine.presets.forEachIndexed { idx, preset ->
                            FilterChip(
                                selected = uiState.presetIndex == idx,
                                onClick = { onSelectPreset(idx) },
                                label = { Text(preset.label) },
                                modifier = Modifier.testTag("exp03_preset_$idx"),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = "切换多头注意力视角 (Multi-Head)",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AttentionHeadRole.entries.forEach { head ->
                            FilterChip(
                                selected = uiState.selectedHead == head,
                                onClick = { onSelectHead(head) },
                                label = { Text("${head.shortName}·${head.title}") },
                                modifier = Modifier.testTag("exp03_head_${head.name}"),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = uiState.selectedHead.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // Causal Mask Toggle
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = labColors.codeSurface,
                        border = BorderStroke(1.dp, labColors.cardBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(
                                    imageVector = if (uiState.causalMaskEnabled) Icons.Filled.Lock else Icons.Filled.LockOpen,
                                    contentDescription = null,
                                    tint = if (uiState.causalMaskEnabled) MaterialTheme.colorScheme.primary else labColors.chartAccent,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = if (uiState.causalMaskEnabled) "因果掩码已开启（GPT 单向解码）" else "因果掩码已关闭（BERT 双向可见）",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = if (uiState.causalMaskEnabled) "右侧未来词权重强制归零，禁止偷看下文" else "当前字可同时关注左侧上文与右侧下文",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Switch(
                                checked = uiState.causalMaskEnabled,
                                onCheckedChange = onToggleCausalMask,
                                modifier = Modifier.testTag("exp03_causal_switch"),
                            )
                        }
                    }
                }
            }

            // Interactive Attention Arc Diagram + Tappable Token Strip
            item {
                LabSurfaceCard(
                    borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "注意力连线图（点选任意字作为 Query）",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "弧线越粗、颜色越深，代表注意力权重越高",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        LabTagChip(
                            text = "Q: 「${tokens[queryIdx]}」",
                            containerColor = labColors.warningContainer,
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Distill-style Arcs Canvas
                    AttentionArcsCanvas(
                        tokenCount = tokens.size,
                        queryIndex = queryIdx,
                        weights = activeRowWeights,
                        causalMaskEnabled = uiState.causalMaskEnabled,
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    // Aligned Interactive Token Strip
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        tokens.forEachIndexed { idx, tok ->
                            val isQuery = idx == queryIdx
                            val isMaskedFuture = uiState.causalMaskEnabled && idx > queryIdx
                            val weight = activeRowWeights.getOrElse(idx) { 0f }

                            val chipBg = when {
                                isQuery -> labColors.chartAccent
                                isMaskedFuture -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                else -> MaterialTheme.colorScheme.primary.copy(alpha = (0.08f + weight * 0.85f).coerceIn(0.08f, 0.93f))
                            }
                            val textColor = when {
                                isQuery -> Color.White
                                isMaskedFuture -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                weight > 0.32f -> Color.White
                                else -> MaterialTheme.colorScheme.onSurface
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .padding(horizontal = 1.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(chipBg)
                                    .clickable { onSelectQuery(idx) }
                                    .padding(vertical = 8.dp)
                                    .testTag("exp03_token_$idx"),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = tok,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (isQuery || weight > 0.25f) FontWeight.Bold else FontWeight.Medium,
                                    color = textColor,
                                    maxLines = 1,
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Top Attended Keys Distribution Bars
                    Text(
                        text = "「${tokens[queryIdx]}」最关注的 Top-${topAttended.size} 上下文词元",
                        style = LabMonoLabel,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        topAttended.forEach { (keyIdx, weight) ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "#$keyIdx「${tokens[keyIdx]}」",
                                    style = LabMonoLabel,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.width(66.dp),
                                )
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(12.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(weight.coerceIn(0.02f, 1f))
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(
                                                if (keyIdx == queryIdx) labColors.chartSecondary else labColors.chartPrimary,
                                            ),
                                    )
                                }
                                Text(
                                    text = String.format("%4.1f%%", weight * 100f),
                                    style = LabMonoLabel,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.width(48.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Full N x N Attention Heatmap Matrix
            item {
                LabSurfaceCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "完整自注意力热力图矩阵 (${tokens.size} × ${tokens.size})",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "纵轴为 Query，横轴为 Key；点击矩阵任意行可切换高亮词",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    AttentionMatrixCanvas(
                        tokens = tokens,
                        weights = uiState.computation.weights,
                        selectedQueryIndex = queryIdx,
                        causalMaskEnabled = uiState.causalMaskEnabled,
                        onSelectRow = onSelectQuery,
                    )
                }
            }

            item {
                CompleteExperimentFooter(
                    lessonCode = lesson.code,
                    keyTakeaway = lesson.keyTakeaway,
                    completed = completed,
                    nextLabel = "下一关 EXP-04",
                    onComplete = onMarkCompleted,
                    onGoNext = onGoNext,
                )
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun AttentionArcsCanvas(
    tokenCount: Int,
    queryIndex: Int,
    weights: FloatArray,
    causalMaskEnabled: Boolean,
) {
    val labColors = AILabTheme.labColors
    val primaryColor = labColors.chartPrimary
    val selfColor = labColors.chartSecondary
    val accentColor = labColors.chartAccent

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(92.dp),
    ) {
        if (tokenCount <= 0) return@Canvas
        val cellW = size.width / tokenCount
        val baseY = size.height - 6.dp.toPx()
        val qX = (queryIndex + 0.5f) * cellW

        for (k in 0 until tokenCount) {
            if (causalMaskEnabled && k > queryIndex) continue
            val w = weights.getOrElse(k) { 0f }
            if (w < 0.03f) continue

            val kX = (k + 0.5f) * cellW
            val strokePx = (1.2f + w * 7.5f).dp.toPx()
            val alpha = (0.18f + w * 0.82f).coerceIn(0.18f, 1f)

            if (k == queryIndex) {
                // Self-attention loop above active token
                val r = (10.dp.toPx() + w * 14.dp.toPx()).coerceAtMost(size.height * 0.4f)
                drawCircle(
                    color = selfColor.copy(alpha = alpha),
                    radius = r,
                    center = Offset(qX, baseY - r),
                    style = Stroke(width = strokePx),
                )
            } else {
                val distRatio = abs(k - queryIndex).toFloat() / tokenCount.coerceAtLeast(1)
                val arcHeight = (20.dp.toPx() + distRatio * (size.height - 22.dp.toPx())).coerceAtMost(size.height - 8.dp.toPx())
                val midX = (qX + kX) / 2f
                val controlY = baseY - arcHeight

                val path = Path().apply {
                    moveTo(qX, baseY)
                    quadraticTo(midX, controlY, kX, baseY)
                }
                drawPath(
                    path = path,
                    color = primaryColor.copy(alpha = alpha),
                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                )
            }
        }

        // Small query origin anchor dot
        drawCircle(
            color = accentColor,
            radius = 4.5.dp.toPx(),
            center = Offset(qX, baseY),
        )
    }
}

@Composable
private fun AttentionMatrixCanvas(
    tokens: List<String>,
    weights: Array<FloatArray>,
    selectedQueryIndex: Int,
    causalMaskEnabled: Boolean,
    onSelectRow: (Int) -> Unit,
) {
    val labColors = AILabTheme.labColors
    val textMeasurer = rememberTextMeasurer()
    val primaryColor = labColors.chartPrimary
    val accentColor = labColors.chartAccent
    val gridColor = labColors.chartGrid
    val maskedBg = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
    val inkColor = MaterialTheme.colorScheme.onSurface
    val subInk = MaterialTheme.colorScheme.onSurfaceVariant

    Surface(
        shape = MaterialTheme.shapes.small,
        color = labColors.codeSurface,
        border = BorderStroke(1.dp, labColors.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1.04f)
            .testTag("exp03_heatmap_canvas"),
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp)
                .pointerInput(tokens.size) {
                    detectTapGestures { offset ->
                        val headerPx = 24.dp.toPx()
                        val gridH = (size.height - headerPx).coerceAtLeast(1f)
                        val relY = offset.y - headerPx
                        if (relY >= 0f && tokens.isNotEmpty()) {
                            val row = ((relY / gridH) * tokens.size).toInt().coerceIn(0, tokens.lastIndex)
                            onSelectRow(row)
                        }
                    }
                },
        ) {
            val n = tokens.size
            if (n == 0) return@Canvas
            val headerSpace = 24.dp.toPx()
            val cellW = (size.width - headerSpace) / n
            val cellH = (size.height - headerSpace) / n

            // Column headers (Keys)
            tokens.forEachIndexed { col, tok ->
                val layout = textMeasurer.measure(
                    text = tok,
                    style = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Medium, color = subInk),
                )
                drawText(
                    textLayoutResult = layout,
                    topLeft = Offset(
                        headerSpace + col * cellW + (cellW - layout.size.width) / 2f,
                        (headerSpace - layout.size.height) / 2f,
                    ),
                )
            }

            // Row headers (Queries) + Matrix cells
            for (row in 0 until n) {
                val isSelectedRow = row == selectedQueryIndex
                val rowLabel = textMeasurer.measure(
                    text = tokens[row],
                    style = TextStyle(
                        fontSize = 10.sp,
                        fontWeight = if (isSelectedRow) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelectedRow) accentColor else inkColor,
                    ),
                )
                drawText(
                    textLayoutResult = rowLabel,
                    topLeft = Offset(
                        (headerSpace - rowLabel.size.width) / 2f,
                        headerSpace + row * cellH + (cellH - rowLabel.size.height) / 2f,
                    ),
                )

                for (col in 0 until n) {
                    val left = headerSpace + col * cellW
                    val top = headerSpace + row * cellH
                    val cellSize = Size(cellW - 1.5.dp.toPx(), cellH - 1.5.dp.toPx())

                    if (causalMaskEnabled && col > row) {
                        // Masked upper-right triangle (-inf)
                        drawRect(
                            color = maskedBg,
                            topLeft = Offset(left, top),
                            size = cellSize,
                        )
                        drawLine(
                            color = gridColor,
                            start = Offset(left + 2f, top + cellSize.height - 2f),
                            end = Offset(left + cellSize.width - 2f, top + 2f),
                            strokeWidth = 1.dp.toPx(),
                        )
                    } else {
                        val w = weights[row][col].coerceIn(0f, 1f)
                        val intensity = (0.06f + w * 0.94f).coerceIn(0.06f, 1f)
                        drawRect(
                            color = primaryColor.copy(alpha = intensity),
                            topLeft = Offset(left, top),
                            size = cellSize,
                        )
                    }
                }
            }

            // Highlight selected Query row outline
            val highlightTop = headerSpace + selectedQueryIndex * cellH
            drawRect(
                color = accentColor,
                topLeft = Offset(headerSpace - 1.dp.toPx(), highlightTop - 1.dp.toPx()),
                size = Size(size.width - headerSpace + 1.dp.toPx(), cellH + 0.5.dp.toPx()),
                style = Stroke(width = 2.dp.toPx()),
            )
        }
    }
}
