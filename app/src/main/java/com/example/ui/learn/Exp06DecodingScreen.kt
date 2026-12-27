package com.example.ui.learn

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.data.model.LabCurriculum
import com.example.engine.learn.DecodingLabEngine
import com.example.ui.components.LabSurfaceCard
import com.example.ui.components.LabTagChip
import com.example.ui.theme.AILabTheme
import com.example.ui.theme.LabMonoLabel
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Exp06DecodingScreen(
    uiState: Exp06UiState,
    completed: Boolean,
    onSelectPreset: (Int) -> Unit,
    onToggleGreedy: (Boolean) -> Unit,
    onUpdateTopK: (Int) -> Unit,
    onUpdateTemperature: (Float) -> Unit,
    onStepOnce: () -> Unit,
    onAutoSix: () -> Unit,
    onReset: () -> Unit,
    onMarkCompleted: () -> Unit,
    onGoToStudio: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val lesson = LabCurriculum.lessons[5]
    val labColors = AILabTheme.labColors
    val canGenerateMore = uiState.tokens.size < 18 && !uiState.isAutoGenerating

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
                .testTag("exp06_scroll_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                ConceptInsightCard(
                    tag = "Decoding & Sampling",
                    title = "为什么大模型总是“一个字一个字”往外吐？",
                    explanation = "大语言模型采用自回归（Autoregressive）解码：每次把上下文窗口里的字送入网络，算出下一个字的概率分布；接着用 Top-K 截断掉长尾低概率词，重新归一化后抽签选出 1 个新字，再拼到句子末尾进入下一轮循环。",
                    formula = "x_{t+1} ~ TopK_Sample( softmax( logits(x_{t-W..t}) / T ) )",
                )
            }

            // Sliding Context Window + Sequence Output Card
            item {
                LabSurfaceCard(
                    borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "自回归上下文滑窗（窗口长度 W = ${uiState.contextWindowSize}）",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        LabTagChip(
                            text = "已生成 ${uiState.traces.size} 字",
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        DecodingLabEngine.presets.forEachIndexed { idx, preset ->
                            FilterChip(
                                selected = uiState.presetIndex == idx,
                                onClick = { onSelectPreset(idx) },
                                label = { Text("${preset.label}「${preset.initialTokens.joinToString("")}」") },
                                modifier = Modifier.testTag("exp06_preset_$idx"),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = labColors.codeSurface,
                        border = BorderStroke(1.dp, labColors.cardBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                uiState.tokens.forEachIndexed { idx, tok ->
                                    val inWindow = idx >= uiState.activeWindowStart
                                    val isGenerated = idx >= uiState.promptLength
                                    val bg = when {
                                        !inWindow -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                        isGenerated -> labColors.positiveContainer
                                        else -> MaterialTheme.colorScheme.primaryContainer
                                    }
                                    val border = when {
                                        !inWindow -> labColors.cardBorder
                                        isGenerated -> labColors.positive
                                        else -> MaterialTheme.colorScheme.primary
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = bg,
                                        border = BorderStroke(if (inWindow) 1.3.dp else 1.dp, border),
                                    ) {
                                        Text(
                                            text = tok,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = if (inWindow) FontWeight.Bold else FontWeight.Normal,
                                            color = if (inWindow) {
                                                MaterialTheme.colorScheme.onSurface
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                                            },
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        )
                                    }
                                }

                                // Next token cursor slot
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = labColors.warningContainer,
                                    border = BorderStroke(1.5.dp, labColors.chartAccent),
                                ) {
                                    Text(
                                        text = "?",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = labColors.chartAccent,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "蓝框=初始提示词  ·  青框=模型自回归新生成  ·  灰暗=已滑出当前上下文窗口",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = onStepOnce,
                            enabled = canGenerateMore,
                            modifier = Modifier
                                .weight(1.3f)
                                .testTag("exp06_step_decode_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("步进生成 1 字")
                        }
                        OutlinedButton(
                            onClick = onAutoSix,
                            enabled = canGenerateMore,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("exp06_auto_decode_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.FastForward,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("连生 6 字")
                        }
                        OutlinedButton(
                            onClick = onReset,
                            modifier = Modifier.testTag("exp06_reset_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.RestartAlt,
                                contentDescription = "重置解码",
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }

            // Sampling Strategy & Live Top-K Filter Table
            item {
                LabSurfaceCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Casino,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = if (uiState.greedyMode) "贪心解码 Greedy（永远选 Top-1）" else "Top-K 温度概率抽签",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = if (uiState.greedyMode) "结果完全确定，但容易单调重复" else "截断冷门词后按归一化概率随机抽签",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Switch(
                            checked = !uiState.greedyMode,
                            onCheckedChange = { samplingOn -> onToggleGreedy(!samplingOn) },
                            modifier = Modifier.testTag("exp06_sampling_switch"),
                        )
                    }

                    if (!uiState.greedyMode) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Top-K 保留候选数",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "K = ${uiState.topK}",
                                style = LabMonoLabel,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Slider(
                            value = uiState.topK.toFloat(),
                            onValueChange = { onUpdateTopK(it.roundToInt()) },
                            valueRange = 1f..6f,
                            steps = 4,
                            modifier = Modifier.testTag("exp06_topk_slider"),
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Temperature 采样温度",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = String.format("T = %.2f", uiState.temperature),
                                style = LabMonoLabel,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Slider(
                            value = uiState.temperature,
                            onValueChange = onUpdateTemperature,
                            valueRange = 0.2f..1.8f,
                            modifier = Modifier.testTag("exp06_temp_slider"),
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "当前位置「?」的候选字 Top-K 过滤与归一化概率",
                        style = LabMonoLabel,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        uiState.candidates.forEachIndexed { idx, cand ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (cand.keptByTopK) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                    },
                                    modifier = Modifier.width(34.dp),
                                ) {
                                    Box(
                                        modifier = Modifier.padding(vertical = 4.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = cand.token,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            textDecoration = if (cand.keptByTopK) TextDecoration.None else TextDecoration.LineThrough,
                                            color = if (cand.keptByTopK) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                            },
                                        )
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(14.dp)
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                ) {
                                    if (cand.keptByTopK) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(cand.samplingProb.coerceIn(0.02f, 1f))
                                                .fillMaxHeight()
                                                .clip(RoundedCornerShape(7.dp))
                                                .background(if (idx == 0) labColors.chartPrimary else labColors.chartSecondary),
                                        )
                                    }
                                }

                                Text(
                                    text = if (cand.keptByTopK) {
                                        String.format("%5.1f%%", cand.samplingProb * 100f)
                                    } else {
                                        "已截断"
                                    },
                                    style = LabMonoLabel,
                                    color = if (cand.keptByTopK) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                    },
                                    modifier = Modifier.width(56.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Sampling Trace History
            if (uiState.traces.isNotEmpty()) {
                item {
                    LabSurfaceCard {
                        Text(
                            text = "自回归抽签回放记录 (${uiState.traces.size} 步)",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            uiState.traces.forEach { trace ->
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = labColors.codeSurface,
                                    border = BorderStroke(1.dp, labColors.cardBorder),
                                ) {
                                    Text(
                                        text = "#${trace.step}「${trace.token}」 ${(trace.sampledProb * 100f).toInt()}% (Top-${trace.rankInTopK})",
                                        style = LabMonoLabel,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                CompleteExperimentFooter(
                    lessonCode = lesson.code,
                    keyTakeaway = lesson.keyTakeaway,
                    completed = completed,
                    nextLabel = "前往训练工坊",
                    onComplete = onMarkCompleted,
                    onGoNext = onGoToStudio,
                )
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}
