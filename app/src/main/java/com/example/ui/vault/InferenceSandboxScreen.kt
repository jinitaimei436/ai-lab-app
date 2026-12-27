package com.example.ui.vault

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.ModelPresets
import com.example.engine.gpt.GeneratedStepDetail
import com.example.ui.components.LabMetricReadout
import com.example.ui.components.LabSurfaceCard
import com.example.ui.components.LabTagChip
import com.example.ui.theme.AILabTheme
import com.example.ui.theme.LabMonoLabel
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun InferenceSandboxScreen(
    uiState: InferenceSandboxUiState,
    onUpdatePrompt: (String) -> Unit,
    onUpdateTemperature: (Float) -> Unit,
    onUpdateTopK: (Int) -> Unit,
    onUpdateMaxTokens: (Int) -> Unit,
    onGenerate: () -> Unit,
    onSelectStep: (Int) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val labColors = AILabTheme.labColors
    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current
    var copiedFeedback by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "离线自回归推理沙盒",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        uiState.experiment?.let { exp ->
                            Text(
                                text = "${exp.name} · ${ModelPresets.formatParamCount(exp.totalParams)}",
                                style = LabMonoLabel,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("inference_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "返回模型档案库",
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                ),
            )
        },
    ) { innerPadding ->
        when {
            uiState.isLoadingModel -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator()
                        Text(
                            text = "正在从本地 .bin 文件装载模型权重与词表...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            uiState.loadError != null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    LabSurfaceCard(borderColor = labColors.danger.copy(alpha = 0.5f)) {
                        Text(
                            text = "模型加载失败",
                            style = MaterialTheme.typography.titleMedium,
                            color = labColors.danger,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = uiState.loadError,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Button(onClick = onBack, modifier = Modifier.fillMaxWidth()) {
                            Text("返回档案库")
                        }
                    }
                }
            }

            else -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .testTag("inference_sandbox_list"),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    // 1. Loaded Model Spec Summary
                    uiState.experiment?.let { exp ->
                        item {
                            LabSurfaceCard(
                                borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Filled.Memory,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "本地实机推理权重已就绪",
                                            style = MaterialTheme.typography.titleSmall,
                                        )
                                    }
                                    LabTagChip(text = "Step ${exp.completedSteps}")
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    LabMetricReadout("总参数", ModelPresets.formatParamCount(exp.totalParams))
                                    LabMetricReadout("词表", "${exp.vocabSize}")
                                    LabMetricReadout("Loss", String.format("%.3f", exp.currentLoss))
                                    LabMetricReadout(
                                        "推理速度",
                                        if (uiState.tokensPerSecond > 0f) {
                                            String.format("%.1f t/s", uiState.tokensPerSecond)
                                        } else {
                                            "--"
                                        },
                                    )
                                }
                            }
                        }
                    }

                    // 2. Prompt Input & Decoding Sampling Controls
                    item {
                        LabSurfaceCard {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Filled.Tune,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "输入提示词与解码采样参数",
                                    style = MaterialTheme.typography.titleMedium,
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            OutlinedTextField(
                                value = uiState.promptInput,
                                onValueChange = onUpdatePrompt,
                                label = { Text("输入中文开头或模块标签（如 [武侠]、问：）") },
                                minLines = 2,
                                maxLines = 4,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("inference_prompt_input"),
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            // Quick prompt / tag chips
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                uiState.quickPrompts.forEach { starter ->
                                    val displayLabel = starter.replace("\n", "↵")
                                    FilterChip(
                                        selected = uiState.promptInput == starter,
                                        onClick = { onUpdatePrompt(starter) },
                                        label = { Text(displayLabel) },
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            // Temperature Slider
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("Temperature 温度（随机性）", style = MaterialTheme.typography.bodySmall)
                                Text(
                                    text = String.format("%.2f", uiState.temperature),
                                    style = LabMonoLabel,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            Slider(
                                value = uiState.temperature,
                                onValueChange = onUpdateTemperature,
                                valueRange = 0.2f..1.8f,
                                modifier = Modifier.testTag("inference_temp_slider"),
                            )

                            // Top-K Slider
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("Top-K 截断候选数", style = MaterialTheme.typography.bodySmall)
                                Text(
                                    text = "K = ${uiState.topK}",
                                    style = LabMonoLabel,
                                    color = MaterialTheme.colorScheme.secondary,
                                )
                            }
                            Slider(
                                value = uiState.topK.toFloat(),
                                onValueChange = { onUpdateTopK(it.roundToInt()) },
                                valueRange = 1f..30f,
                                modifier = Modifier.testTag("inference_topk_slider"),
                            )

                            // Max New Tokens Slider
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("最大续写字数", style = MaterialTheme.typography.bodySmall)
                                Text(
                                    text = "${uiState.maxNewTokens} tokens",
                                    style = LabMonoLabel,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            Slider(
                                value = uiState.maxNewTokens.toFloat(),
                                onValueChange = { onUpdateMaxTokens((it / 4f).roundToInt() * 4) },
                                valueRange = 16f..120f,
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            Button(
                                onClick = {
                                    copiedFeedback = false
                                    onGenerate()
                                },
                                enabled = !uiState.isGenerating,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("inference_generate_button"),
                            ) {
                                if (uiState.isGenerating) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("模型自回归逐字解码中...")
                                } else {
                                    Icon(
                                        imageVector = Icons.Filled.AutoAwesome,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("开始离线自回归生成")
                                }
                            }
                        }
                    }

                    // 3. Interactive Token-by-Token Output & Top-5 Inspector
                    if (uiState.generatedSteps.isNotEmpty()) {
                        item {
                            LabSurfaceCard(
                                borderColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "逐 Token 解码结果（点击任意字查看 Top-5 概率）",
                                        style = MaterialTheme.typography.titleSmall,
                                        modifier = Modifier.weight(1f),
                                    )
                                    IconButton(
                                        onClick = {
                                            clipboard.setText(
                                                AnnotatedString(uiState.lastPromptUsed + uiState.generatedText),
                                            )
                                            copiedFeedback = true
                                        },
                                        modifier = Modifier.testTag("inference_copy_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.ContentCopy,
                                            contentDescription = "复制生成文本",
                                            tint = if (copiedFeedback) labColors.positive else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }

                                // Continuous readable text block
                                Surface(
                                    shape = MaterialTheme.shapes.small,
                                    color = labColors.codeSurface,
                                    border = BorderStroke(1.dp, labColors.cardBorder),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Text(
                                            text = uiState.lastPromptUsed + uiState.generatedText,
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        if (copiedFeedback) {
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = "已复制到剪贴板",
                                                style = LabMonoLabel,
                                                color = labColors.positive,
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = "点击下方蓝色生成的 Token 胶囊，透视模型当时的概率决策：",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(modifier = Modifier.height(8.dp))

                                FlowRow(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("inference_token_flow"),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    // Prompt chip
                                    if (uiState.lastPromptUsed.isNotEmpty()) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant,
                                            border = BorderStroke(1.dp, labColors.cardBorder),
                                        ) {
                                            Text(
                                                text = "Prompt: ${uiState.lastPromptUsed.replace("\n", "↵")}",
                                                style = LabMonoLabel,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                            )
                                        }
                                    }

                                    uiState.generatedSteps.forEachIndexed { idx, step ->
                                        val isSelected = uiState.selectedStepIndex == idx
                                        val label = when (step.tokenText) {
                                            "\n" -> "↵"
                                            " " -> "␣"
                                            "" -> "·"
                                            else -> step.tokenText
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (isSelected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                            },
                                            border = BorderStroke(
                                                width = if (isSelected) 1.5.dp else 1.dp,
                                                color = if (isSelected) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                                                },
                                            ),
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable { onSelectStep(idx) }
                                                .testTag("inference_token_pill_$idx"),
                                        ) {
                                            Text(
                                                text = label,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                color = if (isSelected) {
                                                    MaterialTheme.colorScheme.onPrimary
                                                } else {
                                                    MaterialTheme.colorScheme.onPrimaryContainer
                                                },
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // 4. Selected Step Top-5 Candidate Probability Bar Chart
                        val selectedIdx = uiState.selectedStepIndex
                        val selectedStep = selectedIdx?.let { uiState.generatedSteps.getOrNull(it) }
                        if (selectedIdx != null && selectedStep != null) {
                            item {
                                Top5CandidateInspectorCard(
                                    stepIndex = selectedIdx,
                                    stepDetail = selectedStep,
                                )
                            }
                        }
                    }

                    item { Spacer(modifier = Modifier.height(16.dp)) }
                }
            }
        }
    }
}

@Composable
private fun Top5CandidateInspectorCard(
    stepIndex: Int,
    stepDetail: GeneratedStepDetail,
) {
    val labColors = AILabTheme.labColors
    val chosenLabel = when (stepDetail.tokenText) {
        "\n" -> "↵"
        " " -> "␣"
        else -> stepDetail.tokenText
    }

    LabSurfaceCard(
        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
        modifier = Modifier.testTag("inference_top5_inspector"),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "第 #${stepIndex + 1} 步 Top-5 候选概率分布",
                style = MaterialTheme.typography.titleMedium,
            )
            LabTagChip(
                text = "最终采样：「$chosenLabel」",
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            stepDetail.topCandidates.forEachIndexed { rank, (candLabel, prob) ->
                val isChosen = candLabel == chosenLabel
                val pct = (prob * 100f).coerceIn(0f, 100f)
                val barColor = if (isChosen) MaterialTheme.colorScheme.primary else labColors.chartSecondary

                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = "#${rank + 1}",
                                style = LabMonoLabel,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "「$candLabel」",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = if (isChosen) FontWeight.Bold else FontWeight.Medium,
                                color = if (isChosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            )
                            if (isChosen) {
                                LabTagChip(
                                    text = "已选中",
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary,
                                )
                            }
                        }
                        Text(
                            text = String.format("%.1f%%", pct),
                            style = LabMonoLabel,
                            color = barColor,
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(fraction = prob.coerceIn(0.015f, 1f))
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(5.dp))
                                .background(barColor),
                        )
                    }
                }
            }
        }
    }
}
