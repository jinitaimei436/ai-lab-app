package com.example.ui.learn

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.LabCurriculum
import com.example.engine.learn.LossLabEngine
import com.example.ui.components.LabMetricReadout
import com.example.ui.components.LabSurfaceCard
import com.example.ui.components.LabTagChip
import com.example.ui.theme.AILabTheme
import com.example.ui.theme.LabMonoLabel
import com.example.ui.theme.LabMonoMetricLarge
import kotlin.math.ln

@Composable
fun Exp04LossScreen(
    uiState: Exp04UiState,
    completed: Boolean,
    onSelectScenario: (Int) -> Unit,
    onUpdateTemperature: (Float) -> Unit,
    onUpdateProbeProbability: (Float) -> Unit,
    onMarkCompleted: () -> Unit,
    onGoNext: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val lesson = LabCurriculum.lessons[3]
    val labColors = AILabTheme.labColors
    val analysis = uiState.analysis
    val scenario = uiState.scenario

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
                .testTag("exp04_scroll_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                ConceptInsightCard(
                    tag = "Softmax & Loss",
                    title = "模型如何把“分数”变成概率，又如何被“打分纠错”？",
                    explanation = "Transformer 输出的是一组未经归一化的原始打分（Logits）。经由带温度（Temperature）的 Softmax 变换后成为候选词概率分布；训练时用交叉熵 Loss = -ln(p_target) 衡量模型给“正确答案”分配的概率有多高——猜得越不自信，损失飙升越剧烈！",
                    formula = "p_i = exp(z_i / T) / Σ exp(z_j / T)   |   Loss = -ln(p_target)   |   PPL = e^Loss",
                )
            }

            // Experiment A: Temperature-Scaled Softmax Probability Distribution
            item {
                LabSurfaceCard(
                    borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                ) {
                    Text(
                        text = "实验 A · Temperature 温度重塑概率分布",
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
                        LossLabEngine.scenarios.forEachIndexed { idx, item ->
                            FilterChip(
                                selected = uiState.scenarioIndex == idx,
                                onClick = { onSelectScenario(idx) },
                                label = { Text(item.label) },
                                modifier = Modifier.testTag("exp04_scenario_$idx"),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Prompt + Target readout
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = labColors.codeSurface,
                        border = BorderStroke(1.dp, labColors.cardBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "当前输入上文",
                                    style = LabMonoLabel,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "「${scenario.prompt} ___」",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                            LabTagChip(
                                text = "标准答案「${scenario.targetToken}」",
                                containerColor = labColors.positiveContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Temperature Slider + Presets
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "温度参数 Temperature (T)",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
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
                        valueRange = 0.2f..2.0f,
                        modifier = Modifier.testTag("exp04_temp_slider"),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf("冷静 0.3" to 0.3f, "标准 1.0" to 1.0f, "发散 1.8" to 1.8f).forEach { (label, v) ->
                            FilterChip(
                                selected = kotlin.math.abs(uiState.temperature - v) < 0.06f,
                                onClick = { onUpdateTemperature(v) },
                                label = { Text(label) },
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = LossLabEngine.interpretTemperature(uiState.temperature),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    // Live Probability Bars
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        analysis.candidates.forEach { cand ->
                            val barColor = if (cand.isTarget) labColors.positive else labColors.chartPrimary
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (cand.isTarget) labColors.positiveContainer else MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier.width(36.dp),
                                ) {
                                    Box(
                                        modifier = Modifier.padding(vertical = 4.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = cand.token,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (cand.isTarget) {
                                                MaterialTheme.colorScheme.onSecondaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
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
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(cand.probability.coerceIn(0.015f, 1f))
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(7.dp))
                                            .background(barColor),
                                    )
                                }

                                Text(
                                    text = String.format("%5.1f%%", cand.probability * 100f),
                                    style = LabMonoLabel,
                                    color = if (cand.isTarget) labColors.positive else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.width(52.dp),
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Telemetry strip
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        LabMetricReadout(
                            label = "正确答案概率",
                            value = String.format("%.1f%%", analysis.targetProbability * 100f),
                            accentColor = labColors.positive,
                        )
                        LabMetricReadout(
                            label = "交叉熵 Loss",
                            value = String.format("%.3f", analysis.crossEntropyLoss),
                            accentColor = MaterialTheme.colorScheme.primary,
                        )
                        LabMetricReadout(
                            label = "困惑度 PPL",
                            value = String.format("%.2f", analysis.perplexity),
                        )
                        LabMetricReadout(
                            label = "分布熵 H(P)",
                            value = String.format("%.2f", analysis.entropy),
                            accentColor = labColors.chartAccent,
                        )
                    }
                }
            }

            // Experiment B: Interactive -ln(p) Cross-Entropy Curve
            item {
                val p = uiState.probeProbability
                val lossVal = uiState.probeLoss
                val severityColor = when {
                    p >= 0.7f -> labColors.positive
                    p >= 0.25f -> labColors.chartAccent
                    else -> labColors.danger
                }

                LabSurfaceCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "实验 B · 交叉熵惩罚曲线 L = -ln(p)",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "拖动下方滑块，体会“自信猜错”带来的指数级惩罚",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            text = String.format("%.2f", lossVal),
                            style = LabMonoMetricLarge,
                            color = severityColor,
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    CrossEntropyCurveCanvas(
                        probeP = p,
                        probeLoss = lossVal,
                        accentColor = severityColor,
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "模型分配给正确答案的概率 p",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = String.format("p = %.2f (%.0f%%)", p, p * 100f),
                            style = LabMonoLabel,
                            color = severityColor,
                        )
                    }

                    Slider(
                        value = p,
                        onValueChange = onUpdateProbeProbability,
                        valueRange = 0.02f..0.99f,
                        modifier = Modifier.testTag("exp04_loss_probe_slider"),
                    )

                    Text(
                        text = when {
                            p >= 0.80f -> "模型几乎笃定猜中了正确字，Loss 接近 0，反向传播几乎无需大幅改动权重。"
                            p >= 0.30f -> "模型有些犹豫，Loss 保持中等，梯度会稳步推高正确答案对应的 Logit。"
                            else -> "高危惩罚区！模型给正确答案的概率极低，-ln(p) 陡峭冲顶，产生巨大梯度强力纠偏。"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item {
                CompleteExperimentFooter(
                    lessonCode = lesson.code,
                    keyTakeaway = lesson.keyTakeaway,
                    completed = completed,
                    nextLabel = "下一关 EXP-05",
                    onComplete = onMarkCompleted,
                    onGoNext = onGoNext,
                )
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun CrossEntropyCurveCanvas(
    probeP: Float,
    probeLoss: Float,
    accentColor: Color,
) {
    val labColors = AILabTheme.labColors
    val textMeasurer = rememberTextMeasurer()
    val curveColor = labColors.chartPrimary
    val gridColor = labColors.chartGrid
    val subInk = MaterialTheme.colorScheme.onSurfaceVariant

    Surface(
        shape = MaterialTheme.shapes.small,
        color = labColors.codeSurface,
        border = BorderStroke(1.dp, labColors.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .height(176.dp),
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 32.dp, end = 16.dp, top = 16.dp, bottom = 24.dp),
        ) {
            val w = size.width
            val h = size.height
            val maxLossY = 4.2f

            // Horizontal grid lines for Loss = 0, 1, 2, 3, 4
            for (yVal in 0..4) {
                val y = h * (1f - yVal / maxLossY)
                drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 1.dp.toPx())
                val label = textMeasurer.measure(
                    text = "$yVal",
                    style = TextStyle(fontSize = 10.sp, color = subInk),
                )
                drawText(label, topLeft = Offset(-22.dp.toPx(), y - label.size.height / 2f))
            }

            // Vertical axis ticks for p = 0.25, 0.5, 0.75, 1.0
            listOf(0.25f, 0.5f, 0.75f, 1.0f).forEach { tick ->
                val x = w * tick
                drawLine(gridColor, Offset(x, 0f), Offset(x, h), strokeWidth = 1.dp.toPx())
                val label = textMeasurer.measure(
                    text = String.format("%.2f", tick),
                    style = TextStyle(fontSize = 10.sp, color = subInk),
                )
                drawText(label, topLeft = Offset(x - label.size.width / 2f, h + 4.dp.toPx()))
            }

            // Plot smooth -ln(p) curve from p = 0.016 to 1.0
            val path = Path()
            val samples = 80
            for (i in 0..samples) {
                val p = 0.016f + (1f - 0.016f) * (i.toFloat() / samples)
                val l = (-ln(p.toDouble())).toFloat().coerceAtMost(maxLossY)
                val x = w * p
                val y = h * (1f - l / maxLossY)
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(
                path = path,
                color = curveColor,
                style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round),
            )

            // Active probe crosshair + glowing point
            val px = w * probeP.coerceIn(0.016f, 1f)
            val py = h * (1f - probeLoss.coerceAtMost(maxLossY) / maxLossY)
            val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))
            drawLine(accentColor.copy(alpha = 0.6f), Offset(px, h), Offset(px, py), strokeWidth = 1.4.dp.toPx(), pathEffect = dash)
            drawLine(accentColor.copy(alpha = 0.6f), Offset(0f, py), Offset(px, py), strokeWidth = 1.4.dp.toPx(), pathEffect = dash)

            drawCircle(accentColor.copy(alpha = 0.22f), radius = 12.dp.toPx(), center = Offset(px, py))
            drawCircle(accentColor, radius = 6.dp.toPx(), center = Offset(px, py))
            drawCircle(Color.White, radius = 2.5.dp.toPx(), center = Offset(px, py))
        }
    }
}
