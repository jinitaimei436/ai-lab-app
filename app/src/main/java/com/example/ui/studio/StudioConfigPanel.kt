package com.example.ui.studio

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.CorpusEntity
import com.example.data.model.CorpusMixStrategy
import com.example.data.model.ModelArchitecturePreset
import com.example.data.model.ModelPresets
import com.example.data.model.TrainingStatus
import com.example.engine.corpus.CorpusModuleRule
import com.example.ui.components.LabMetricReadout
import com.example.ui.components.LabSurfaceCard
import com.example.ui.components.LabTagChip
import com.example.ui.components.ParameterDistributionBar
import com.example.ui.theme.AILabTheme
import com.example.ui.theme.LabMonoLabel
import com.example.ui.theme.LabMonoMetricLarge
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudioConfigPanel(
    uiState: TrainingStudioUiState,
    viewModel: TrainingStudioViewModel,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val labColors = AILabTheme.labColors
    val cfg = uiState.config
    val breakdown = uiState.paramBreakdown
    val totalParamsFloat = breakdown.totalParams.coerceAtLeast(1L).toFloat()

    var showAdvancedArch by remember { mutableStateOf(false) }
    var showPasteDialog by remember { mutableStateOf(false) }
    var showCleaningSheet by remember { mutableStateOf(false) }
    var editingRuleCorpus by remember { mutableStateOf<CorpusEntity?>(null) }
    var previewCorpus by remember { mutableStateOf<CorpusEntity?>(null) }

    // Zero-permission SAF multi-file picker supporting .txt, .jsonl, .json, .md, .csv training files
    val multiFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.importCorpusFiles(context, uris)
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("studio_config_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Optional import status feedback banner
        uiState.importStatusMessage?.let { msg ->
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
                            .padding(start = 14.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = viewModel::dismissImportBanner) {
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

        // 1. Live Exact 1M–2M Parameter Dashboard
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
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "实时参数量仪表盘",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    LabTagChip(
                        text = "词表 ≈ ${uiState.estimatedVocabSize}",
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Column {
                        Text(
                            text = "精确总参数量",
                            style = LabMonoLabel,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = ModelPresets.formatParamCount(breakdown.totalParams),
                            style = LabMonoMetricLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    LabMetricReadout(
                        label = "权重文件",
                        value = ModelPresets.formatByteSize(breakdown.weightBytes),
                    )
                    LabMetricReadout(
                        label = "训练内存",
                        value = String.format("%.1f MB", breakdown.estimatedTrainingMemoryMb),
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                ParameterDistributionBar(
                    embeddingRatio = breakdown.embeddingParams / totalParamsFloat,
                    attentionRatio = breakdown.attentionParams / totalParamsFloat,
                    ffnRatio = breakdown.ffnParams / totalParamsFloat,
                    lmHeadRatio = breakdown.lmHeadParams / totalParamsFloat,
                )
            }
        }

        // 2. Intuitive Corpus Volume & Overfit/Duration Visualizer
        item {
            CorpusVolumeVisualizerCard(diagnosis = uiState.volumeDiagnosis)
        }

        // 3. Modular Multi-Corpus Mixer Workbench
        item {
            LabSurfaceCard(
                borderColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Layers,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "模块化语料与混合器",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    LabTagChip(
                        text = "已混 ${uiState.selectedCorpora.size} 个模块",
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "已原生整合模块化语料清洗拼装工具：支持批量导入 .txt / .md / .csv / .json / .jsonl（自动识别 UTF-8 / GBK / GB18030），按模块设定前缀标签、采样倍率与防泄漏训练/验证切分。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = {
                            multiFilePicker.launch(
                                arrayOf("text/*", "application/json", "application/octet-stream"),
                            )
                        },
                        enabled = !uiState.isImportingFiles,
                        modifier = Modifier
                            .weight(1.3f)
                            .testTag("studio_import_files_button"),
                    ) {
                        if (uiState.isImportingFiles) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.FileUpload,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (uiState.isImportingFiles) "导入解析中..." else "批量导入语料文件")
                    }

                    OutlinedButton(
                        onClick = { showPasteDialog = true },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("studio_paste_corpus_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("粘贴新建")
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = { showCleaningSheet = true },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("studio_cleaning_rules_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CleaningServices,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (cfg.pipelineConfig.enabled) "清洗规则(已启)" else "清洗规则(关闭)")
                    }

                    OutlinedButton(
                        onClick = viewModel::runCorpusHealthCheck,
                        enabled = !uiState.isRunningHealthCheck && uiState.selectedCorpora.isNotEmpty(),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("studio_health_check_button"),
                    ) {
                        if (uiState.isRunningHealthCheck) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.HealthAndSafety,
                                contentDescription = null,
                                modifier = Modifier.size(17.dp),
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (uiState.isRunningHealthCheck) "体检中..." else "一键语料体检")
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Mix Composition Stacked Bar
                val normMix = uiState.normalizedSelectedCorpora
                val mixColors = listOf(
                    labColors.chartPrimary,
                    labColors.chartSecondary,
                    labColors.chartAccent,
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                    labColors.danger.copy(alpha = 0.75f),
                )
                if (normMix.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    ) {
                        normMix.forEachIndexed { idx, (_, ratio) ->
                            Box(
                                modifier = Modifier
                                    .weight(ratio.coerceAtLeast(0.02f))
                                    .fillMaxSize()
                                    .background(mixColors[idx % mixColors.size]),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = normMix.joinToString("  ·  ") { (c, r) -> "${c.title} ${(r * 100f).roundToInt()}%" },
                        style = LabMonoLabel,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Mix Strategy Chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CorpusMixStrategy.entries.forEach { strategy ->
                        FilterChip(
                            selected = cfg.mixStrategy == strategy,
                            onClick = { viewModel.selectMixStrategy(strategy) },
                            label = { Text(strategy.title) },
                            modifier = Modifier.testTag("studio_mix_strategy_${strategy.name}"),
                        )
                    }
                }
                Text(
                    text = cfg.mixStrategy.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Modular Corpus Items with Multi-Select Checkbox + Weight Slider
        items(uiState.allCorpora, key = { it.id }) { corpus ->
            val rawWeight = cfg.selectedCorpusWeights[corpus.id]
            val selected = rawWeight != null
            val normalizedPercent = uiState.normalizedSelectedCorpora
                .firstOrNull { it.first.id == corpus.id }
                ?.second
                ?.times(100f)
                ?.roundToInt() ?: 0

            val moduleRule = cfg.moduleRules[corpus.id] ?: CorpusModuleRule()
            ModularCorpusItemCard(
                corpus = corpus,
                selected = selected,
                weight = rawWeight ?: 0.5f,
                normalizedPercent = normalizedPercent,
                moduleRule = moduleRule,
                showWeightSlider = selected && uiState.selectedCorpora.size > 1,
                onToggle = { viewModel.toggleCorpusSelection(corpus.id) },
                onWeightChange = { viewModel.updateCorpusWeight(corpus.id, it) },
                onEditRule = { editingRuleCorpus = corpus },
                onPreview = { previewCorpus = corpus },
                onDelete = if (!corpus.isBuiltIn) {
                    { viewModel.deleteCustomCorpus(corpus) }
                } else {
                    null
                },
            )
        }

        // 4. Model Scale Presets & Custom Hyperparameters + 30-60 Min Long-Run Setup
        item {
            LabSurfaceCard {
                Text(
                    text = "模型规模预设与长时训练配置",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = cfg.experimentName,
                    onValueChange = viewModel::updateExperimentName,
                    label = { Text("实验模型名称") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("studio_exp_name_input"),
                )

                Spacer(modifier = Modifier.height(12.dp))

                // 1.0M / 1.5M / 2.0M Preset Cards
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ModelPresets.all.forEach { preset ->
                        PresetSelectRow(
                            preset = preset,
                            selected = cfg.selectedPresetId == preset.id,
                            vocabSize = uiState.estimatedVocabSize,
                            onClick = { viewModel.applyPreset(preset) },
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Expandable Fine-Tune Architecture Sliders
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "d=${cfg.dModel} · L=${cfg.nLayers} · H=${cfg.nHeads} · ctx=${cfg.contextLen}",
                        style = LabMonoLabel,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    TextButton(
                        onClick = { showAdvancedArch = !showAdvancedArch },
                        modifier = Modifier.testTag("studio_toggle_advanced_arch"),
                    ) {
                        Text(if (showAdvancedArch) "收起微调" else "进阶架构微调")
                        Icon(
                            imageVector = if (showAdvancedArch) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                AnimatedVisibility(visible = showAdvancedArch) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("隐藏层维度 d_model", style = MaterialTheme.typography.bodySmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(128, 160, 192).forEach { dim ->
                                FilterChip(
                                    selected = cfg.dModel == dim,
                                    onClick = { viewModel.updateDModel(dim) },
                                    label = { Text("$dim") },
                                )
                            }
                        }

                        Text("Transformer 层数 n_layers (${cfg.nLayers})", style = MaterialTheme.typography.bodySmall)
                        Slider(
                            value = cfg.nLayers.toFloat(),
                            onValueChange = { viewModel.updateNLayers(it.roundToInt()) },
                            valueRange = 2f..6f,
                            steps = 3,
                        )

                        Text("注意力头数 n_heads (自动匹配 d_model 整除)", style = MaterialTheme.typography.bodySmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ModelPresets.validHeadCountsFor(cfg.dModel).forEach { heads ->
                                FilterChip(
                                    selected = cfg.nHeads == heads,
                                    onClick = { viewModel.updateNHeads(heads) },
                                    label = { Text("$heads 头") },
                                )
                            }
                        }

                        Text("上下文窗口 context_len", style = MaterialTheme.typography.bodySmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(32, 48, 64).forEach { ctx ->
                                FilterChip(
                                    selected = cfg.contextLen == ctx,
                                    onClick = { viewModel.updateContextLen(ctx) },
                                    label = { Text("$ctx") },
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("基础学习率 Learning Rate", style = MaterialTheme.typography.bodySmall)
                            Text(
                                text = String.format("%.4f", cfg.learningRate),
                                style = LabMonoLabel,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        Slider(
                            value = cfg.learningRate,
                            onValueChange = viewModel::updateLearningRate,
                            valueRange = 0.0005f..0.005f,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Long-Run Training Steps & Estimated Duration
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "目标训练步数 (支持 30–60 分钟长时实训)",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "${cfg.targetSteps} 步",
                        style = LabMonoLabel,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }

                Slider(
                    value = cfg.targetSteps.toFloat(),
                    onValueChange = { viewModel.updateTargetSteps((it / 50f).roundToInt() * 50) },
                    valueRange = 100f..15000f,
                    modifier = Modifier.testTag("studio_steps_slider"),
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        "体验 400步" to 400,
                        "中程 2000步" to 2000,
                        "约30分 6000步" to 6000,
                        "约60分 12000步" to 12000,
                    ).forEach { (label, steps) ->
                        FilterChip(
                            selected = cfg.targetSteps == steps,
                            onClick = { viewModel.updateTargetSteps(steps) },
                            label = { Text(label) },
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "预计本轮耗时：${uiState.estimatedRunDurationLabel}（每 40 步自动落盘权重，随时可暂停/续训）",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "长时训练保持屏幕常亮",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "防止系统休眠中断半小时以上的本地 CPU 训练",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = cfg.keepScreenOn,
                        onCheckedChange = viewModel::toggleKeepScreenOn,
                        modifier = Modifier.testTag("studio_keep_screen_switch"),
                    )
                }
            }
        }

        // Primary Launch CTA
        item {
            val isRunning = uiState.monitor.status == TrainingStatus.TRAINING
            Button(
                onClick = {
                    if (isRunning) {
                        viewModel.switchTab(StudioTab.MONITOR)
                    } else {
                        viewModel.startFreshTraining()
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("studio_start_training_button"),
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isRunning) {
                        "训练进行中 · 切换到实时监控台"
                    } else {
                        "启动 ${ModelPresets.formatParamCount(breakdown.totalParams)} 本地从零训练"
                    },
                    style = MaterialTheme.typography.titleSmall,
                )
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }

    // Paste New Corpus Dialog
    if (showPasteDialog) {
        var pasteTitle by remember { mutableStateOf("") }
        var pasteContent by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showPasteDialog = false },
            title = { Text("粘贴新建语料模块") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = pasteTitle,
                        onValueChange = { pasteTitle = it },
                        label = { Text("模块名称（如：古风散文集）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = pasteContent,
                        onValueChange = { pasteContent = it },
                        label = { Text("粘贴中文训练文本（至少 20 字）") },
                        minLines = 5,
                        maxLines = 8,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.addPastedCorpus(pasteTitle, pasteContent)
                        showPasteDialog = false
                    },
                ) {
                    Text("保存并加入混合器")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPasteDialog = false }) {
                    Text("取消")
                }
            },
        )
    }

    // Corpus Preview Bottom Sheet
    previewCorpus?.let { corpus ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { previewCorpus = null },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LabTagChip(text = corpus.category)
                    LabTagChip(
                        text = ModelPresets.formatTokenCount(corpus.charCount.toLong()),
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    LabTagChip(
                        text = "唯一字 ${corpus.uniqueCharCount}",
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = corpus.title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (corpus.filePath.isNotBlank()) {
                    Text(
                        text = "大文件磁盘流式存储 · 下方展示前 2,400 字预览",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = labColors.codeSurface,
                    border = BorderStroke(1.dp, labColors.cardBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                ) {
                    Text(
                        text = corpus.content,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(14.dp),
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = { previewCorpus = null },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("关闭预览")
                }
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }

    editingRuleCorpus?.let { corpus ->
        val existingRule = cfg.moduleRules[corpus.id] ?: CorpusModuleRule()
        CorpusModuleRuleDialog(
            corpus = corpus,
            initialRule = existingRule,
            onSave = { updated ->
                viewModel.updateModuleRule(corpus.id, updated)
                editingRuleCorpus = null
            },
            onDismiss = { editingRuleCorpus = null },
        )
    }

    if (showCleaningSheet) {
        CorpusCleaningSettingsSheet(
            pipelineConfig = cfg.pipelineConfig,
            onUpdate = viewModel::updatePipelineConfig,
            onDismiss = { showCleaningSheet = false },
        )
    }

    uiState.healthReport?.let { report ->
        CorpusHealthReportSheet(
            report = report,
            onExportTrain = { ctx, uri -> viewModel.exportAssembledSplit(ctx, uri, isValidation = false) },
            onExportVal = { ctx, uri -> viewModel.exportAssembledSplit(ctx, uri, isValidation = true) },
            onDismiss = viewModel::dismissHealthReport,
        )
    }
}

@Composable
private fun ModularCorpusItemCard(
    corpus: CorpusEntity,
    selected: Boolean,
    weight: Float,
    normalizedPercent: Int,
    moduleRule: CorpusModuleRule,
    showWeightSlider: Boolean,
    onToggle: () -> Unit,
    onWeightChange: (Float) -> Unit,
    onEditRule: () -> Unit,
    onPreview: () -> Unit,
    onDelete: (() -> Unit)?,
) {
    val labColors = AILabTheme.labColors
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onToggle)
            .testTag("studio_corpus_module_${corpus.id}"),
        shape = MaterialTheme.shapes.medium,
        color = if (selected) {
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.25f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.secondary else labColors.cardBorder,
        ),
    ) {
        Column(modifier = Modifier.padding(start = 6.dp, end = 6.dp, top = 8.dp, bottom = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Checkbox(
                    checked = selected,
                    onCheckedChange = { onToggle() },
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = corpus.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        LabTagChip(
                            text = corpus.category,
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (moduleRule.tag.isNotBlank()) {
                            LabTagChip(text = moduleRule.tag)
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    val ruleHint = buildString {
                        append(ModelPresets.formatTokenCount(corpus.charCount.toLong()))
                        append(" · 唯一字 ${corpus.uniqueCharCount}")
                        if (moduleRule.repeatFactor != 1.0f) {
                            append(" · 倍率×${String.format("%.2g", moduleRule.repeatFactor)}")
                        }
                    }
                    Text(
                        text = ruleHint,
                        style = LabMonoLabel,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }

                IconButton(
                    onClick = onEditRule,
                    modifier = Modifier.testTag("studio_corpus_rule_btn_${corpus.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Tune,
                        contentDescription = "配置 ${corpus.title} 预处理规则",
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(20.dp),
                    )
                }

                IconButton(onClick = onPreview) {
                    Icon(
                        imageVector = Icons.Filled.Visibility,
                        contentDescription = "预览 ${corpus.title}",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }

                if (onDelete != null) {
                    IconButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "删除 ${corpus.title}",
                            tint = labColors.danger,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            if (showWeightSlider) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "混合占比 $normalizedPercent%",
                        style = LabMonoLabel,
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.width(88.dp),
                    )
                    Slider(
                        value = weight,
                        onValueChange = onWeightChange,
                        valueRange = 0.1f..1.0f,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun PresetSelectRow(
    preset: ModelArchitecturePreset,
    selected: Boolean,
    vocabSize: Int,
    onClick: () -> Unit,
) {
    val labColors = AILabTheme.labColors
    val params = ModelPresets.calculateParamBreakdown(
        vocabSize = vocabSize,
        dModel = preset.dModel,
        nLayers = preset.nLayers,
        contextLen = preset.contextLen,
    ).totalParams

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick)
            .testTag("studio_preset_row_${preset.id}"),
        shape = MaterialTheme.shapes.small,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f) else labColors.codeSurface,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else labColors.cardBorder,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = preset.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    LabTagChip(
                        text = preset.badge,
                        containerColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = preset.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = ModelPresets.formatParamCount(params),
                style = LabMonoLabel,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}
