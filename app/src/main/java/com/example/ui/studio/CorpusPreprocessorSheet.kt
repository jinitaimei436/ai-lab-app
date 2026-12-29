package com.example.ui.studio

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.CorpusEntity
import com.example.engine.corpus.CorpusHealthReport
import com.example.engine.corpus.CorpusModuleRule
import com.example.engine.corpus.CorpusPipelineConfig
import com.example.engine.corpus.CorpusPreprocessorEngine
import com.example.engine.corpus.CorpusSplitMode
import com.example.engine.corpus.HealthTipSeverity
import com.example.engine.corpus.TextCleaningConfig
import com.example.ui.components.LabMetricReadout
import com.example.ui.components.LabTagChip
import com.example.ui.theme.AILabTheme
import com.example.ui.theme.LabMonoLabel
import kotlin.math.roundToInt

@Composable
fun CorpusModuleRuleDialog(
    corpus: CorpusEntity,
    initialRule: CorpusModuleRule,
    onSave: (CorpusModuleRule) -> Unit,
    onDismiss: () -> Unit,
) {
    var tag by remember { mutableStateOf(initialRule.tag) }
    var repeatFactor by remember { mutableFloatStateOf(initialRule.repeatFactor) }
    var splitMode by remember { mutableStateOf(initialRule.splitMode) }
    var separator by remember { mutableStateOf(initialRule.separator) }
    var field by remember { mutableStateOf(initialRule.field) }
    var template by remember { mutableStateOf(initialRule.template) }

    val fmt = remember(corpus.filePath, corpus.category) {
        CorpusPreprocessorEngine.normalizeFormatHint(
            corpus.filePath.ifBlank { corpus.category },
        )
    }
    val isStructured = fmt == ".csv" || fmt == ".json" || fmt == ".jsonl"

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("模块预处理规则", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = "${corpus.title} ($fmt)",
                    style = LabMonoLabel,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = tag,
                    onValueChange = { tag = it.take(24) },
                    label = { Text("风格前缀标签 tag（如 [武侠]、[闲聊]）") },
                    placeholder = { Text("留空则不加标签") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("module_rule_tag_input"),
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf("", "[武侠]", "[闲聊]", "[古风]", "[百科]", "[笔记]").forEach { presetTag ->
                        FilterChip(
                            selected = tag == presetTag,
                            onClick = { tag = presetTag },
                            label = { Text(presetTag.ifEmpty { "无标签" }) },
                        )
                    }
                }

                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("采样倍率 repeat / weight", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = "×${String.format("%.2f", repeatFactor)}",
                            style = LabMonoLabel,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Text(
                        text = if (repeatFactor < 1f) {
                            "下采样：先随机抽取 ${(repeatFactor * 100).roundToInt()}% 再切分训练/验证集"
                        } else if (repeatFactor > 1f) {
                            "防泄漏上采样：仅对训练集重复 ×${String.format("%.2f", repeatFactor)}，验证集保持去重"
                        } else {
                            "原始比例 1:1 采样"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Slider(
                        value = repeatFactor,
                        onValueChange = { repeatFactor = (it * 4f).roundToInt() / 4f },
                        valueRange = 0.25f..4.0f,
                        steps = 14,
                    )
                }

                if (!isStructured) {
                    Text("TXT / MD 切分方式 (split_mode)", style = MaterialTheme.typography.bodyMedium)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        CorpusSplitMode.entries.forEach { mode ->
                            FilterChip(
                                selected = splitMode == mode,
                                onClick = { splitMode = mode },
                                label = { Text(mode.label) },
                            )
                        }
                    }
                    if (splitMode == CorpusSplitMode.SEPARATOR) {
                        OutlinedTextField(
                            value = separator,
                            onValueChange = { separator = it },
                            label = { Text("自定义分隔符（默认 ---）") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                } else {
                    Text(
                        text = "结构化字段提取 (CSV / JSON / JSONL)",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    OutlinedTextField(
                        value = field,
                        onValueChange = { field = it },
                        label = { Text("单字段名 field（如 text、content，留空自动识别）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = template,
                        onValueChange = { template = it },
                        label = { Text("多字段拼接模板 template（优先生效）") },
                        placeholder = { Text("问：{question}\n答：{answer}") },
                        minLines = 2,
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        initialRule.copy(
                            tag = tag.trim(),
                            repeatFactor = repeatFactor,
                            splitMode = splitMode,
                            separator = separator.ifBlank { "---" },
                            field = field.trim(),
                            template = template.trim(),
                        ),
                    )
                },
                modifier = Modifier.testTag("module_rule_save_button"),
            ) {
                Text("保存模块规则")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CorpusCleaningSettingsSheet(
    pipelineConfig: CorpusPipelineConfig,
    onUpdate: ((CorpusPipelineConfig) -> CorpusPipelineConfig) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var removePatternsText by remember(pipelineConfig.cleaning.removePatterns) {
        mutableStateOf(pipelineConfig.cleaning.removePatterns.joinToString("\n"))
    }
    var dropPatternsText by remember(pipelineConfig.cleaning.dropIfMatch) {
        mutableStateOf(pipelineConfig.cleaning.dropIfMatch.joinToString("\n"))
    }
    var boundaryText by remember(pipelineConfig.boundary) {
        mutableStateOf(pipelineConfig.boundary)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.CleaningServices,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "语料深度清洗与防泄漏拼装规则",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            ToggleRuleRow(
                title = "启用深度清洗与模块化拼装流水线",
                subtitle = "训练前自动执行清洗、去重、防泄漏切分、标签边界拼装与全局打乱",
                checked = pipelineConfig.enabled,
                onCheckedChange = { checked -> onUpdate { it.copy(enabled = checked) } },
            )

            HorizontalDivider()

            val clean = pipelineConfig.cleaning
            ToggleRuleRow(
                title = "统一中文全角标点",
                subtitle = "将英文半角标点转为中文全角（保留小数点与时间冒号），显著缩减 1M 模型词表",
                checked = clean.normalizePunctuation,
                onCheckedChange = { v -> onUpdate { it.copy(cleaning = it.cleaning.copy(normalizePunctuation = v)) } },
            )
            ToggleRuleRow(
                title = "清理网页链接 (URL) 与 HTML 标签",
                subtitle = "移除 http/www 链接、HTML 实体与不可见零宽控制字符",
                checked = clean.removeUrls && clean.removeHtml,
                onCheckedChange = { v ->
                    onUpdate { it.copy(cleaning = it.cleaning.copy(removeUrls = v, removeHtml = v)) }
                },
            )
            ToggleRuleRow(
                title = "压缩多余空行与条目精确去重",
                subtitle = "合并连续空白并在切分前按条目去重，杜绝训练/验证集泄漏",
                checked = pipelineConfig.deduplicate && clean.collapseBlankLines,
                onCheckedChange = { v ->
                    onUpdate {
                        it.copy(
                            deduplicate = v,
                            cleaning = it.cleaning.copy(collapseBlankLines = v),
                        )
                    }
                },
            )

            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("过滤过短条目 (min_chars)", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = "${clean.minChars} 字",
                        style = LabMonoLabel,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Slider(
                    value = clean.minChars.toFloat(),
                    onValueChange = { v ->
                        onUpdate { it.copy(cleaning = it.cleaning.copy(minChars = v.roundToInt())) }
                    },
                    valueRange = 2f..40f,
                )
            }

            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("训练集切分比例 (train_ratio)", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = "${(pipelineConfig.trainRatio * 100).roundToInt()}% 训练 / ${((1f - pipelineConfig.trainRatio) * 100).roundToInt()}% 验证",
                        style = LabMonoLabel,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                }
                Slider(
                    value = pipelineConfig.trainRatio,
                    onValueChange = { v ->
                        val snapped = (v * 20f).roundToInt() / 20f
                        onUpdate { it.copy(trainRatio = snapped.coerceIn(0.70f, 0.95f)) }
                    },
                    valueRange = 0.70f..0.95f,
                )
            }

            OutlinedTextField(
                value = boundaryText,
                onValueChange = {
                    boundaryText = it.take(12)
                    onUpdate { cfg -> cfg.copy(boundary = boundaryText) }
                },
                label = { Text("条目结束边界符 boundary（默认 ===）") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = removePatternsText,
                onValueChange = {
                    removePatternsText = it
                    val list = it.lines().map { l -> l.trim() }.filter { l -> l.isNotEmpty() }
                    onUpdate { cfg -> cfg.copy(cleaning = cfg.cleaning.copy(removePatterns = list)) }
                },
                label = { Text("局部剔除正则 remove_patterns（每行一条）") },
                minLines = 3,
                maxLines = 5,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = dropPatternsText,
                onValueChange = {
                    dropPatternsText = it
                    val list = it.lines().map { l -> l.trim() }.filter { l -> l.isNotEmpty() }
                    onUpdate { cfg -> cfg.copy(cleaning = cfg.cleaning.copy(dropIfMatch = list)) }
                },
                label = { Text("命中整条丢弃 drop_if_match（每行一条）") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        val def = CorpusPipelineConfig()
                        removePatternsText = TextCleaningConfig.DEFAULT_REMOVE_PATTERNS.joinToString("\n")
                        dropPatternsText = TextCleaningConfig.DEFAULT_DROP_PATTERNS.joinToString("\n")
                        boundaryText = def.boundary
                        onUpdate { def }
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("恢复默认规则")
                }
                Button(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("cleaning_rules_done_button"),
                ) {
                    Text("完成设置")
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CorpusHealthReportSheet(
    report: CorpusHealthReport,
    onExportTrain: (android.content.Context, android.net.Uri) -> Unit,
    onExportVal: (android.content.Context, android.net.Uri) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val labColors = AILabTheme.labColors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val exportTrainLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri ->
        if (uri != null) onExportTrain(context, uri)
    }
    val exportValLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri ->
        if (uri != null) onExportVal(context, uri)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.HealthAndSafety,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "AI 语料体检报告 (Dry-Run)",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                LabTagChip(text = "${report.moduleStats.size} 模块")
            }

            Surface(
                shape = MaterialTheme.shapes.medium,
                color = labColors.codeSurface,
                border = BorderStroke(1.dp, labColors.cardBorder),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "整体规模与词表分布",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        LabMetricReadout(
                            label = "总体积",
                            value = CorpusPreprocessorEngine.formatByteSize(report.totalBytes),
                        )
                        LabMetricReadout(
                            label = "总条目",
                            value = "${report.totalEntries} 条",
                        )
                        LabMetricReadout(
                            label = "唯一词表",
                            value = "${report.vocabSize} 字",
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        LabMetricReadout(
                            label = "汉字词表",
                            value = "${report.hanziVocabCount} 字",
                        )
                        LabMetricReadout(
                            label = "平均句长",
                            value = String.format("%.1f 字/条", report.avgCharsPerEntry),
                        )
                        LabMetricReadout(
                            label = "仅现1次字",
                            value = "${report.rareCharCount} (${String.format("%.1f%%", report.rareCharRatioPercent)})",
                        )
                    }
                    Text(
                        text = "训练集 ${CorpusPreprocessorEngine.formatByteSize(report.trainBytes)} · 验证集 ${CorpusPreprocessorEngine.formatByteSize(report.valBytes)} · 共 ${report.totalChars} 字",
                        style = LabMonoLabel,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Text(
                text = "模块配比明细（防泄漏切分后）",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                report.moduleStats.forEach { stat ->
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, labColors.cardBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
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
                                        text = stat.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    if (stat.tag.isNotEmpty()) {
                                        LabTagChip(text = stat.tag)
                                    }
                                }
                                Text(
                                    text = "${String.format("%.1f%%", stat.charSharePercent)}",
                                    style = LabMonoLabel,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "有效 ${stat.validEntryCount}/${stat.rawEntryCount} 条 -> 训练 ${stat.trainEntries} / 验证 ${stat.valEntries} · 倍率 ×${String.format("%.2g", stat.repeatFactor)}",
                                style = LabMonoLabel,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            Text(
                text = "1M–2M 小模型智能诊断建议",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                report.tips.forEach { tip ->
                    val accent = when (tip.severity) {
                        HealthTipSeverity.GOOD -> labColors.positive
                        HealthTipSeverity.WARNING -> labColors.warning
                        HealthTipSeverity.RISK -> labColors.danger
                    }
                    val icon = when (tip.severity) {
                        HealthTipSeverity.GOOD -> Icons.Filled.CheckCircle
                        HealthTipSeverity.WARNING -> Icons.Filled.WarningAmber
                        HealthTipSeverity.RISK -> Icons.Filled.ErrorOutline
                    }
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = accent.copy(alpha = 0.09f),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(20.dp),
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = tip.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = accent,
                                )
                                Text(
                                    text = tip.detail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = { exportTrainLauncher.launch("train.txt") },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("health_export_train_button"),
                ) {
                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("导出 train.txt")
                }
                OutlinedButton(
                    onClick = { exportValLauncher.launch("val.txt") },
                    enabled = report.valBytes > 0L,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("health_export_val_button"),
                ) {
                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("导出 val.txt")
                }
            }

            Button(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("health_report_close_button"),
            ) {
                Text("确认并返回训练配置")
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@Composable
private fun ToggleRuleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
