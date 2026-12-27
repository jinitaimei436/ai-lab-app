package com.example.ui.learn

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.MergeType
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.LabCurriculum
import com.example.engine.learn.TokenChipItem
import com.example.engine.learn.TokenizationLabEngine
import com.example.ui.components.LabMetricReadout
import com.example.ui.components.LabSurfaceCard
import com.example.ui.components.LabTagChip
import com.example.ui.theme.AILabTheme
import com.example.ui.theme.LabMonoLabel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Exp01TokenizationScreen(
    uiState: Exp01UiState,
    completed: Boolean,
    onUpdateText: (String) -> Unit,
    onStepBpeOnce: () -> Unit,
    onStepBpeFive: () -> Unit,
    onResetBpe: () -> Unit,
    onMarkCompleted: () -> Unit,
    onGoNext: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val lesson = LabCurriculum.lessons[0]
    val result = uiState.result
    val labColors = AILabTheme.labColors
    var showVocabTable by remember { mutableStateOf(false) }

    val canMergeMore = result.nextCandidatePair != null && result.nextCandidatePair.third >= 2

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
                .testTag("exp01_scroll_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                ConceptInsightCard(
                    tag = "Tokenization & BPE",
                    title = "为什么大语言模型先要把文字切碎？",
                    explanation = "神经网络本质是矩阵乘法机器，无法直接读取汉字。分词器先将文本拆为字符/子词并查表映射为整数 ID；现代 LLM 常用的 BPE 算法会不断统计“出现最频繁的相邻字对”并合并为新词元，用更短的序列传递更多信息。",
                    formula = "Text → [Token₁, Token₂, ...] → [ID₁, ID₂, ...]  |  BPE: merge(argmax freq(a, b))",
                )
            }

            // Input & Sample Selector
            item {
                LabSurfaceCard {
                    Text(
                        text = "实验语料输入",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TokenizationLabEngine.sampleSentences.forEachIndexed { idx, (label, sentence) ->
                            FilterChip(
                                selected = uiState.inputText == sentence,
                                onClick = { onUpdateText(sentence) },
                                label = { Text(text = label) },
                                modifier = Modifier.testTag("exp01_sample_chip_$idx"),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedTextField(
                        value = uiState.inputText,
                        onValueChange = onUpdateText,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("exp01_text_input"),
                        label = { Text("输入任意中英文句子实时观察分词") },
                        minLines = 2,
                        maxLines = 4,
                        supportingText = {
                            Text(
                                text = "提示：包含重复词语（如“人工智能”、“明月”）更能直观看到 BPE 高频合并效果",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        },
                    )
                }
            }

            // Live Metrics Strip
            item {
                LabSurfaceCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        LabMetricReadout(
                            label = "原始字数",
                            value = "${result.originalCharCount}",
                        )
                        LabMetricReadout(
                            label = "当前 Token",
                            value = "${result.tokens.size}",
                            accentColor = MaterialTheme.colorScheme.primary,
                        )
                        LabMetricReadout(
                            label = "词表大小",
                            value = "${result.vocabEntries.size}",
                        )
                        LabMetricReadout(
                            label = "序列压缩比",
                            value = String.format("%.2fx", result.compressionRatio),
                            accentColor = labColors.positive,
                        )
                    }
                }
            }

            // Visual Colored Token Capsules
            item {
                LabSurfaceCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "实时 Token 序列与数字 ID",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        LabTagChip(
                            text = if (uiState.merges.isEmpty()) "字符级" else "BPE ${uiState.merges.size} 轮",
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        result.tokens.forEach { item ->
                            TokenCapsule(item = item)
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "带蓝框标记的胶囊表示经 BPE 合并产生的新词元（多字合一）",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // BPE Step-by-Step Control Workbench
            item {
                LabSurfaceCard(
                    borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MergeType,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = "BPE 高频字对合并步进器",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = labColors.codeSurface,
                        border = BorderStroke(1.dp, labColors.cardBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        val cand = result.nextCandidatePair
                        val candidateText = if (cand != null && cand.third >= 2) {
                            "下一最高频相邻对：\"${cand.first}\" + \"${cand.second}\"  →  \"${cand.first}${cand.second}\"（共出现 ${cand.third} 次）"
                        } else {
                            "已无出现 ≥2 次的重复相邻字对，BPE 合并收敛完成！"
                        }
                        Text(
                            text = candidateText,
                            style = LabMonoLabel,
                            color = if (canMergeMore) MaterialTheme.colorScheme.primary else labColors.positive,
                            modifier = Modifier.padding(12.dp),
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = onStepBpeOnce,
                            enabled = canMergeMore,
                            modifier = Modifier
                                .weight(1.3f)
                                .testTag("exp01_bpe_step_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("合并 1 步")
                        }
                        OutlinedButton(
                            onClick = onStepBpeFive,
                            enabled = canMergeMore,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("exp01_bpe_fast_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.FastForward,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("连合 5 步")
                        }
                        OutlinedButton(
                            onClick = onResetBpe,
                            enabled = uiState.merges.isNotEmpty(),
                            modifier = Modifier.testTag("exp01_bpe_reset_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.RestartAlt,
                                contentDescription = "重置合并",
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }

                    if (result.mergeHistory.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(14.dp))
                        HorizontalDivider(color = labColors.cardBorder)
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "已学习的 BPE 合并规则表 (${result.mergeHistory.size})",
                            style = LabMonoLabel,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        result.mergeHistory.reversed().take(6).forEach { rule ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 3.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "#${rule.step}  \"${rule.left}\" + \"${rule.right}\" → \"${rule.merged}\"",
                                    style = LabMonoLabel,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "ID ${rule.newTokenId} · ×${rule.frequency}",
                                    style = LabMonoLabel,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            }

            // Collapsible Vocab Dictionary Inspector
            item {
                LabSurfaceCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "词表映射字典 (${result.vocabEntries.size} 项)",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        TextButton(
                            onClick = { showVocabTable = !showVocabTable },
                            modifier = Modifier.testTag("exp01_toggle_vocab_button"),
                        ) {
                            Text(if (showVocabTable) "收起" else "展开查看")
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = if (showVocabTable) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }

                    AnimatedVisibility(visible = showVocabTable) {
                        FlowRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            result.vocabEntries.forEach { (id, tokenText) ->
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = labColors.codeSurface,
                                    border = BorderStroke(1.dp, labColors.cardBorder),
                                ) {
                                    Text(
                                        text = "$id: $tokenText",
                                        style = LabMonoLabel,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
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
                    nextLabel = "下一关 EXP-02",
                    onComplete = onMarkCompleted,
                    onGoNext = onGoNext,
                )
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun TokenCapsule(item: TokenChipItem) {
    val palette = AILabTheme.labColors.tokenPalette
    val bgColor = palette[item.colorIndex % palette.size]
    val borderColor = if (item.isMerged) {
        MaterialTheme.colorScheme.primary
    } else {
        AILabTheme.labColors.cardBorder
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = bgColor,
        border = BorderStroke(if (item.isMerged) 1.5.dp else 1.dp, borderColor),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = if (item.text == " ") "␣" else item.text,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (item.isMerged) FontWeight.Bold else FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "#${item.id}",
                style = LabMonoLabel,
                color = if (item.isMerged) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
    }
}
