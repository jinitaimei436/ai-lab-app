package com.example.ui.learn

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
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
import com.example.engine.learn.EmbeddingLabEngine
import com.example.engine.learn.SemanticCluster
import com.example.engine.learn.SemanticWordNode
import com.example.ui.components.LabSurfaceCard
import com.example.ui.components.LabTagChip
import com.example.ui.theme.AILabTheme
import com.example.ui.theme.LabMonoLabel
import com.example.ui.theme.LabMonoMetricLarge
import com.example.ui.theme.LabMonoMetricMedium
import kotlin.math.abs
import kotlin.math.hypot

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Exp02EmbeddingScreen(
    uiState: Exp02UiState,
    completed: Boolean,
    onSelectWord: (String) -> Unit,
    onSelectPair: (String, String) -> Unit,
    onSelectOrderPair: (Int) -> Unit,
    onTogglePE: (Boolean) -> Unit,
    onUpdatePeStrength: (Float) -> Unit,
    onMarkCompleted: () -> Unit,
    onGoNext: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val lesson = LabCurriculum.lessons[1]
    val labColors = AILabTheme.labColors
    val sim = uiState.cosineSimilarity
    val orderComp = uiState.orderComparison

    val simColor = when {
        sim >= 0.75f -> labColors.positive
        sim >= 0.25f -> labColors.chartAccent
        else -> labColors.danger
    }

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
                .testTag("exp02_scroll_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                ConceptInsightCard(
                    tag = "Embedding & PosEnc",
                    title = "词向量如何让机器“理解语义与顺序”？",
                    explanation = "每个 Token ID 会查表映射成高维浮点数向量（Embedding）。经过训练，语义相近的词会在空间里聚成一团，用余弦相似度就能衡量关联强弱。但仅靠词向量分不清先后语序，因此 Transformer 还会叠加正弦/余弦位置编码（Positional Encoding）。",
                    formula = "cos(A, B) = (A · B) / (‖A‖‖B‖)   |   PE(pos, 2i) = sin(pos / 10000^(2i/d))",
                )
            }

            // Experiment A: 2D Interactive Semantic Star-Map
            item {
                LabSurfaceCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(
                                text = "实验 A · 2D 语义向量星图",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "直接点击星图中任意两个词节点，测算余弦相似度",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Quick comparison presets
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = uiState.wordAId == "libai" && uiState.wordBId == "dufu",
                            onClick = { onSelectPair("libai", "dufu") },
                            label = { Text("李白 vs 杜甫") },
                            modifier = Modifier.testTag("exp02_pair_poets"),
                        )
                        FilterChip(
                            selected = uiState.wordAId == "algo" && uiState.wordBId == "model",
                            onClick = { onSelectPair("algo", "model") },
                            label = { Text("算法 vs 模型") },
                            modifier = Modifier.testTag("exp02_pair_tech"),
                        )
                        FilterChip(
                            selected = uiState.wordAId == "libai" && uiState.wordBId == "chip",
                            onClick = { onSelectPair("libai", "chip") },
                            label = { Text("李白 vs 芯片 (跨领域)") },
                            modifier = Modifier.testTag("exp02_pair_cross"),
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    SemanticStarMapCanvas(
                        nodes = EmbeddingLabEngine.wordNodes,
                        wordA = uiState.wordA,
                        wordB = uiState.wordB,
                        similarity = sim,
                        similarityColor = simColor,
                        onTapNode = onSelectWord,
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // Live Cosine Readout Card
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = labColors.codeSurface,
                        border = BorderStroke(1.dp, simColor.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "词 A「${uiState.wordA.word}」 ↔ 词 B「${uiState.wordB.word}」",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = EmbeddingLabEngine.interpretSimilarity(sim),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = simColor,
                                )
                            }
                            Text(
                                text = String.format("%+.2f", sim),
                                style = LabMonoMetricLarge,
                                color = simColor,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // 8D Vector Fingerprint Bars
                    Text(
                        text = "8 维词向量数值指纹对比 (正值钴蓝 / 负值琥珀)",
                        style = LabMonoLabel,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    VectorFingerprintRow(label = uiState.wordA.word, vector = uiState.wordA.vector8D)
                    Spacer(modifier = Modifier.height(6.dp))
                    VectorFingerprintRow(label = uiState.wordB.word, vector = uiState.wordB.vector8D)

                    Spacer(modifier = Modifier.height(10.dp))

                    // Accessible word chips fallback for quick selection
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        EmbeddingLabEngine.wordNodes.forEach { node ->
                            val isSelected = node.id == uiState.wordAId || node.id == uiState.wordBId
                            FilterChip(
                                selected = isSelected,
                                onClick = { onSelectWord(node.id) },
                                label = { Text(node.word) },
                                modifier = Modifier.testTag("exp02_word_${node.id}"),
                            )
                        }
                    }
                }
            }

            // Experiment B: Positional Encoding & Word Order Sensitivity
            item {
                LabSurfaceCard(
                    borderColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "实验 B · 位置编码开关实验",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "相同汉字调换顺序，模型分得清“谁对谁”吗？",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = uiState.peEnabled,
                            onCheckedChange = onTogglePE,
                            modifier = Modifier.testTag("exp02_pe_switch"),
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        EmbeddingLabEngine.orderPairs.forEachIndexed { idx, (a, b) ->
                            FilterChip(
                                selected = uiState.orderPairIndex == idx,
                                onClick = { onSelectOrderPair(idx) },
                                label = { Text("${a.joinToString("")} vs ${b.joinToString("")}") },
                                modifier = Modifier.testTag("exp02_order_pair_$idx"),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "位置编码注入强度",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "${(uiState.peStrength * 100).toInt()}%",
                            style = LabMonoLabel,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Slider(
                        value = uiState.peStrength,
                        onValueChange = onUpdatePeStrength,
                        valueRange = 0f..1f,
                        modifier = Modifier.testTag("exp02_pe_slider"),
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    // Sinusoidal Positional Encoding Wave Visualizer
                    SinusoidalPeCanvas(
                        peWaves = orderComp.peWavesByPos,
                        tokens = orderComp.sentenceA,
                        enabled = uiState.peEnabled,
                        strength = uiState.peStrength,
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    val activeSim = orderComp.similarityWithPE
                    val blindOrder = !uiState.peEnabled || uiState.peStrength < 0.05f
                    val statusColor = if (blindOrder) labColors.danger else labColors.positive

                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = if (blindOrder) {
                            labColors.dangerContainer.copy(alpha = 0.45f)
                        } else {
                            labColors.positiveContainer.copy(alpha = 0.45f)
                        },
                        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "「${orderComp.sentenceA.joinToString("")}」与「${orderComp.sentenceB.joinToString("")}」表征相似度",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = String.format("%.3f", activeSim),
                                    style = LabMonoMetricMedium,
                                    color = statusColor,
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (blindOrder) {
                                    "关闭位置编码时，两句话的词袋向量完全重合（相似度 1.000），模型彻底分不清谁是主语！"
                                } else {
                                    "注入正弦/余弦位置波形后，第 0 位与第 2 位获得截然不同的坐标偏移，模型成功分辨出语序差异！"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            item {
                CompleteExperimentFooter(
                    lessonCode = lesson.code,
                    keyTakeaway = lesson.keyTakeaway,
                    completed = completed,
                    nextLabel = "下一关 EXP-03",
                    onComplete = onMarkCompleted,
                    onGoNext = onGoNext,
                )
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun SemanticStarMapCanvas(
    nodes: List<SemanticWordNode>,
    wordA: SemanticWordNode,
    wordB: SemanticWordNode,
    similarity: Float,
    similarityColor: Color,
    onTapNode: (String) -> Unit,
) {
    val labColors = AILabTheme.labColors
    val textMeasurer = rememberTextMeasurer()
    val surfaceBg = labColors.codeSurface
    val gridColor = labColors.chartGrid
    val inkColor = MaterialTheme.colorScheme.onSurface
    val subInk = MaterialTheme.colorScheme.onSurfaceVariant

    val poetryColor = labColors.chartPrimary
    val techColor = labColors.chartSecondary
    val foodColor = labColors.chartAccent

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = surfaceBg,
        border = BorderStroke(1.dp, labColors.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1.35f)
            .testTag("exp02_star_map_canvas"),
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(nodes) {
                    detectTapGestures { tapOffset ->
                        val w = size.width.toFloat()
                        val h = size.height.toFloat()
                        val hit = nodes.minByOrNull { node ->
                            hypot(tapOffset.x - node.x * w, tapOffset.y - node.y * h)
                        }
                        if (hit != null) {
                            val dist = hypot(tapOffset.x - hit.x * w, tapOffset.y - hit.y * h)
                            if (dist <= size.width * 0.14f) {
                                onTapNode(hit.id)
                            }
                        }
                    }
                },
        ) {
            val w = size.width
            val h = size.height

            // Research grid lines
            val cols = 6
            val rows = 4
            for (c in 1 until cols) {
                val x = w * c / cols
                drawLine(gridColor, Offset(x, 0f), Offset(x, h), strokeWidth = 1.dp.toPx())
            }
            for (r in 1 until rows) {
                val y = h * r / rows
                drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 1.dp.toPx())
            }

            // Soft cluster halos
            drawCircle(
                color = poetryColor.copy(alpha = 0.08f),
                radius = w * 0.21f,
                center = Offset(w * 0.25f, h * 0.30f),
            )
            drawCircle(
                color = techColor.copy(alpha = 0.08f),
                radius = w * 0.21f,
                center = Offset(w * 0.77f, h * 0.35f),
            )
            drawCircle(
                color = foodColor.copy(alpha = 0.08f),
                radius = w * 0.22f,
                center = Offset(w * 0.50f, h * 0.75f),
            )

            // Cluster Labels
            val clusterStyle = TextStyle(fontSize = 10.sp, color = subInk, fontWeight = FontWeight.Medium)
            drawText(textMeasurer, "古典诗词簇", Offset(w * 0.06f, h * 0.05f), style = clusterStyle)
            drawText(textMeasurer, "科技与AI簇", Offset(w * 0.68f, h * 0.05f), style = clusterStyle)
            drawText(textMeasurer, "日常饮食簇", Offset(w * 0.42f, h * 0.90f), style = clusterStyle)

            // Similarity bridge between Word A and Word B
            val posA = Offset(wordA.x * w, wordA.y * h)
            val posB = Offset(wordB.x * w, wordB.y * h)
            drawLine(
                color = similarityColor,
                start = posA,
                end = posB,
                strokeWidth = 3.dp.toPx(),
                cap = StrokeCap.Round,
                pathEffect = if (similarity < 0.35f) PathEffect.dashPathEffect(floatArrayOf(12f, 10f)) else null,
            )

            // Midpoint cosine badge
            val mid = Offset((posA.x + posB.x) / 2f, (posA.y + posB.y) / 2f)
            val badgeText = String.format("cos %+.2f", similarity)
            val badgeLayout = textMeasurer.measure(
                text = badgeText,
                style = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Bold, color = similarityColor),
            )
            drawCircle(
                color = surfaceBg.copy(alpha = 0.92f),
                radius = badgeLayout.size.width * 0.56f,
                center = mid,
            )
            drawText(
                textLayoutResult = badgeLayout,
                topLeft = Offset(
                    mid.x - badgeLayout.size.width / 2f,
                    mid.y - badgeLayout.size.height / 2f,
                ),
            )

            // Draw nodes
            nodes.forEach { node ->
                val center = Offset(node.x * w, node.y * h)
                val isA = node.id == wordA.id
                val isB = node.id == wordB.id
                val selected = isA || isB
                val clusterColor = when (node.cluster) {
                    SemanticCluster.POETRY -> poetryColor
                    SemanticCluster.TECH -> techColor
                    SemanticCluster.FOOD -> foodColor
                }

                if (selected) {
                    drawCircle(
                        color = clusterColor.copy(alpha = 0.22f),
                        radius = 16.dp.toPx(),
                        center = center,
                    )
                }
                drawCircle(
                    color = if (selected) clusterColor else clusterColor.copy(alpha = 0.55f),
                    radius = if (selected) 8.dp.toPx() else 5.5.dp.toPx(),
                    center = center,
                )
                if (selected) {
                    drawCircle(
                        color = Color.White,
                        radius = 3.dp.toPx(),
                        center = center,
                    )
                }

                val labelLayout = textMeasurer.measure(
                    text = node.word,
                    style = TextStyle(
                        fontSize = if (selected) 12.sp else 11.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) inkColor else subInk,
                    ),
                )
                drawText(
                    textLayoutResult = labelLayout,
                    topLeft = Offset(
                        (center.x - labelLayout.size.width / 2f).coerceIn(4f, w - labelLayout.size.width - 4f),
                        (center.y + 10.dp.toPx()).coerceAtMost(h - labelLayout.size.height - 2f),
                    ),
                )
            }
        }
    }
}

@Composable
private fun VectorFingerprintRow(
    label: String,
    vector: FloatArray,
) {
    val labColors = AILabTheme.labColors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.width(42.dp),
        )
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            vector.forEach { v ->
                val mag = abs(v).coerceIn(0.08f, 1f)
                val barColor = if (v >= 0f) {
                    labColors.chartPrimary.copy(alpha = 0.2f + 0.8f * mag)
                } else {
                    labColors.chartAccent.copy(alpha = 0.2f + 0.8f * mag)
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(24.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(barColor),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = String.format("%+.1f", v),
                        style = TextStyle(fontSize = 9.sp, fontWeight = FontWeight.Medium),
                        color = if (mag > 0.55f) Color.White else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun SinusoidalPeCanvas(
    peWaves: List<FloatArray>,
    tokens: List<String>,
    enabled: Boolean,
    strength: Float,
) {
    val labColors = AILabTheme.labColors
    val waveColors = listOf(labColors.chartPrimary, labColors.chartSecondary, labColors.chartAccent)

    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tokens.forEachIndexed { idx, tok ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(waveColors[idx % waveColors.size]),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Pos $idx「$tok」",
                        style = LabMonoLabel,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Surface(
            shape = MaterialTheme.shapes.small,
            color = labColors.codeSurface,
            border = BorderStroke(1.dp, labColors.cardBorder),
            modifier = Modifier
                .fillMaxWidth()
                .height(92.dp),
        ) {
            Canvas(modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp)) {
                val w = size.width
                val h = size.height
                val midY = h / 2f

                // Baseline y = 0
                drawLine(
                    color = labColors.chartGrid,
                    start = Offset(0f, midY),
                    end = Offset(w, midY),
                    strokeWidth = 1.dp.toPx(),
                )

                val ampScale = if (enabled) strength.coerceIn(0f, 1f) else 0f
                peWaves.forEachIndexed { posIdx, wave ->
                    if (wave.size < 2) return@forEachIndexed
                    val path = Path()
                    val stepX = w / (wave.size - 1).coerceAtLeast(1)
                    wave.forEachIndexed { dIdx, value ->
                        val x = dIdx * stepX
                        val y = midY - value * ampScale * (h * 0.42f)
                        if (dIdx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(
                        path = path,
                        color = waveColors[posIdx % waveColors.size].copy(alpha = if (enabled) 0.92f else 0.25f),
                        style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round),
                    )
                }
            }
        }
    }
}
