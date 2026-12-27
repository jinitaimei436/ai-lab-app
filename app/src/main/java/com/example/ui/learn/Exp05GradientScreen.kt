package com.example.ui.learn

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.LabCurriculum
import com.example.engine.learn.DescentStatus
import com.example.engine.learn.GradientLabEngine
import com.example.engine.learn.MicroOverfitStep
import com.example.engine.learn.TerrainPoint
import com.example.ui.components.LabMetricReadout
import com.example.ui.components.LabSurfaceCard
import com.example.ui.components.LabTagChip
import com.example.ui.theme.AILabTheme
import com.example.ui.theme.LabMonoLabel
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sqrt

@Composable
fun Exp05GradientScreen(
    uiState: Exp05UiState,
    completed: Boolean,
    onUpdateLr: (Float) -> Unit,
    onStepOnce: () -> Unit,
    onToggleAuto: () -> Unit,
    onResetTerrain: () -> Unit,
    onSelectOverfitPhrase: (Int) -> Unit,
    onRunOverfitDemo: () -> Unit,
    onMarkCompleted: () -> Unit,
    onGoNext: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val lesson = LabCurriculum.lessons[4]
    val labColors = AILabTheme.labColors
    val pt = uiState.currentPoint
    val gradNorm = hypot(pt.gradW1, pt.gradW2)

    val statusColor = when (uiState.status) {
        DescentStatus.READY -> MaterialTheme.colorScheme.onSurfaceVariant
        DescentStatus.DESCENDING -> MaterialTheme.colorScheme.primary
        DescentStatus.CONVERGED -> labColors.positive
        DescentStatus.OSCILLATING -> labColors.danger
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
                .testTag("exp05_scroll_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                ConceptInsightCard(
                    tag = "Backprop & LR",
                    title = "模型如何顺着梯度“摸黑下山”变聪明？",
                    explanation = "反向传播利用链式求导算出每个参数对 Loss 的偏导数（梯度 ∇L），指向误差上升最快的方向；只要朝反方向迈出一步 w ← w - η·∇L，Loss 就会下降。步幅 η 即学习率（Learning Rate）：太小爬得慢，太大容易在峡谷两侧反复震荡甚至飞出谷底！",
                    formula = "w_new = w_old - η · ∇L(w_old)   (η = Learning Rate)",
                )
            }

            // Experiment A: 2D Loss Contour Terrain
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
                                text = "实验 A · 2D 损失等高线地形",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "青色靶心是最低 Loss 谷底，橙色箭头是负梯度方向",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        LabTagChip(
                            text = uiState.status.label,
                            containerColor = statusColor.copy(alpha = 0.14f),
                            contentColor = statusColor,
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    LossContourCanvas(
                        trajectory = uiState.trajectory,
                        learningRate = uiState.learningRate,
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        LabMetricReadout(label = "迭代步数", value = "${uiState.trajectory.size - 1}")
                        LabMetricReadout(
                            label = "当前 Loss",
                            value = String.format("%.3f", pt.loss),
                            accentColor = statusColor,
                        )
                        LabMetricReadout(
                            label = "梯度范数 ‖∇L‖",
                            value = String.format("%.2f", gradNorm),
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "学习率 Learning Rate (η)",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = String.format("η = %.2f", uiState.learningRate),
                            style = LabMonoLabel,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Slider(
                        value = uiState.learningRate,
                        onValueChange = onUpdateLr,
                        valueRange = 0.02f..0.56f,
                        modifier = Modifier.testTag("exp05_lr_slider"),
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        GradientLabEngine.lrPresets.forEachIndexed { idx, (label, lrVal) ->
                            FilterChip(
                                selected = abs(uiState.learningRate - lrVal) < 0.015f,
                                onClick = { onUpdateLr(lrVal) },
                                label = { Text(label) },
                                modifier = Modifier.testTag("exp05_lr_preset_$idx"),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = onToggleAuto,
                            modifier = Modifier
                                .weight(1.2f)
                                .testTag("exp05_auto_button"),
                        ) {
                            Icon(
                                imageVector = if (uiState.isAutoDescending) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (uiState.isAutoDescending) "暂停下降" else "自动下降")
                        }
                        OutlinedButton(
                            onClick = onStepOnce,
                            enabled = !uiState.isAutoDescending,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("exp05_step_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SkipNext,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("单步")
                        }
                        OutlinedButton(
                            onClick = onResetTerrain,
                            modifier = Modifier.testTag("exp05_reset_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.RestartAlt,
                                contentDescription = "重置起点",
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }

            // Experiment B: Real 3-Second 2-Layer Neural Net Micro-Overfit Demo
            item {
                val steps = uiState.visibleOverfitSteps
                val latest = steps.lastOrNull()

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
                                text = "实验 B · 真实神经网络 3 秒闪电过拟合",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "在手机上实时运行 60 步真实反向传播，见证乱码变成完整诗句",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        LabTagChip(
                            text = "2-Layer MLP",
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        GradientLabEngine.overfitTargets.forEachIndexed { idx, (label, _) ->
                            FilterChip(
                                selected = uiState.overfitPhraseIndex == idx,
                                onClick = { onSelectOverfitPhrase(idx) },
                                label = { Text(label) },
                                modifier = Modifier.testTag("exp05_overfit_phrase_$idx"),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = labColors.codeSurface,
                        border = BorderStroke(1.dp, labColors.cardBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = "目标训练句子：${uiState.overfitTargetText}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            if (latest != null) {
                                Text(
                                    text = "Step ${latest.step}/60  ·  Loss = ${String.format("%.3f", latest.loss)}",
                                    style = LabMonoLabel,
                                    color = if (latest.loss < 0.25f) labColors.positive else MaterialTheme.colorScheme.primary,
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "模型当前生成：${latest.generatedPreview}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (latest.generatedPreview == uiState.overfitTargetText) {
                                        labColors.positive
                                    } else {
                                        labColors.chartAccent
                                    },
                                )
                            } else {
                                Text(
                                    text = "点击下方按钮，从随机初始化权重开始真实反向传播训练",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    if (steps.size >= 2) {
                        Spacer(modifier = Modifier.height(10.dp))
                        MiniLossSparklineCanvas(steps = steps)
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Button(
                        onClick = onRunOverfitDemo,
                        enabled = !uiState.isRunningOverfit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("exp05_run_overfit_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Bolt,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            if (uiState.isRunningOverfit) "正在实时反向传播迭代..." else "启动 60 步真实反向传播演示",
                        )
                    }
                }
            }

            item {
                CompleteExperimentFooter(
                    lessonCode = lesson.code,
                    keyTakeaway = lesson.keyTakeaway,
                    completed = completed,
                    nextLabel = "下一关 EXP-06",
                    onComplete = onMarkCompleted,
                    onGoNext = onGoNext,
                )
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun LossContourCanvas(
    trajectory: List<TerrainPoint>,
    learningRate: Float,
) {
    val labColors = AILabTheme.labColors
    val primaryColor = labColors.chartPrimary
    val positiveColor = labColors.positive
    val accentColor = labColors.chartAccent
    val gridColor = labColors.chartGrid

    Surface(
        shape = MaterialTheme.shapes.small,
        color = labColors.codeSurface,
        border = BorderStroke(1.dp, labColors.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1.42f)
            .testTag("exp05_contour_canvas"),
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(10.dp)) {
            val w = size.width
            val h = size.height

            // Map world coordinates w1 in [-2.4, 2.4], w2 in [-1.8, 1.8] to canvas pixels
            fun toScreen(w1: Float, w2: Float): Offset {
                val nx = (w1 + 2.4f) / 4.8f
                val ny = 1f - (w2 + 1.8f) / 3.6f
                return Offset(nx * w, ny * h)
            }

            // Subtle coordinate axes
            val origin = toScreen(0f, 0f)
            drawLine(gridColor, Offset(0f, origin.y), Offset(w, origin.y), strokeWidth = 1.dp.toPx())
            drawLine(gridColor, Offset(origin.x, 0f), Offset(origin.x, h), strokeWidth = 1.dp.toPx())

            // Draw concentric anisotropic contour ellipses around minimum (MIN_W1, MIN_W2)
            val minScreen = toScreen(GradientLabEngine.MIN_W1, GradientLabEngine.MIN_W2)
            val levels = listOf(0.25f, 0.65f, 1.3f, 2.3f, 3.6f, 5.2f)
            levels.forEachIndexed { idx, level ->
                val rxWorld = sqrt(level / 0.45f)
                val ryWorld = sqrt(level / 2.4f)
                val rxPx = (rxWorld / 4.8f) * w
                val ryPx = (ryWorld / 3.6f) * h
                val alpha = (0.48f - idx * 0.06f).coerceAtLeast(0.12f)
                drawOval(
                    color = primaryColor.copy(alpha = alpha),
                    topLeft = Offset(minScreen.x - rxPx, minScreen.y - ryPx),
                    size = Size(rxPx * 2f, ryPx * 2f),
                    style = Stroke(width = 1.3.dp.toPx()),
                )
            }

            // Valley minimum target bullseye
            drawCircle(positiveColor.copy(alpha = 0.22f), radius = 11.dp.toPx(), center = minScreen)
            drawCircle(positiveColor, radius = 4.5.dp.toPx(), center = minScreen)

            // Optimization trajectory path
            if (trajectory.size >= 2) {
                val path = Path()
                trajectory.forEachIndexed { i, pt ->
                    val pos = toScreen(pt.w1, pt.w2)
                    if (i == 0) path.moveTo(pos.x, pos.y) else path.lineTo(pos.x, pos.y)
                }
                drawPath(
                    path = path,
                    color = accentColor,
                    style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round),
                )
                trajectory.dropLast(1).forEach { pt ->
                    drawCircle(
                        color = accentColor.copy(alpha = 0.55f),
                        radius = 2.8.dp.toPx(),
                        center = toScreen(pt.w1, pt.w2),
                    )
                }
            }

            // Current parameter ball + predicted negative gradient vector preview
            val cur = trajectory.last()
            val curPos = toScreen(cur.w1, cur.w2)
            val nextPreviewW1 = (cur.w1 - learningRate * cur.gradW1).coerceIn(-2.4f, 2.4f)
            val nextPreviewW2 = (cur.w2 - learningRate * cur.gradW2).coerceIn(-1.8f, 1.8f)
            val previewPos = toScreen(nextPreviewW1, nextPreviewW2)

            drawLine(
                color = accentColor.copy(alpha = 0.75f),
                start = curPos,
                end = previewPos,
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round,
            )

            drawCircle(primaryColor.copy(alpha = 0.22f), radius = 12.dp.toPx(), center = curPos)
            drawCircle(primaryColor, radius = 6.dp.toPx(), center = curPos)
            drawCircle(Color.White, radius = 2.5.dp.toPx(), center = curPos)
        }
    }
}

@Composable
private fun MiniLossSparklineCanvas(steps: List<MicroOverfitStep>) {
    val labColors = AILabTheme.labColors
    val primaryColor = labColors.chartSecondary
    val gridColor = labColors.chartGrid

    Surface(
        shape = MaterialTheme.shapes.small,
        color = labColors.codeSurface,
        border = BorderStroke(1.dp, labColors.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .height(92.dp),
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(12.dp)) {
            val w = size.width
            val h = size.height
            val maxLoss = (steps.maxOfOrNull { it.loss } ?: 2.5f).coerceAtLeast(0.5f)

            drawLine(gridColor, Offset(0f, h), Offset(w, h), strokeWidth = 1.dp.toPx())
            drawLine(gridColor, Offset(0f, h * 0.5f), Offset(w, h * 0.5f), strokeWidth = 1.dp.toPx())

            val path = Path()
            val denom = (steps.size - 1).coerceAtLeast(1)
            steps.forEachIndexed { idx, s ->
                val x = w * (idx.toFloat() / denom)
                val y = h * (1f - (s.loss / maxLoss).coerceIn(0f, 1f))
                if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(
                path = path,
                color = primaryColor,
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round),
            )
            val last = steps.last()
            val lastY = h * (1f - (last.loss / maxLoss).coerceIn(0f, 1f))
            drawCircle(primaryColor, radius = 4.dp.toPx(), center = Offset(w, lastY))
        }
    }
}
