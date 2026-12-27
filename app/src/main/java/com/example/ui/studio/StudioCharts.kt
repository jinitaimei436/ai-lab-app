package com.example.ui.studio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.CorpusVolumeDiagnosis
import com.example.data.model.CorpusVolumeZone
import com.example.data.model.LossPoint
import com.example.data.model.ModelPresets
import com.example.data.model.ValLossPoint
import com.example.ui.components.LabMetricReadout
import com.example.ui.components.LabSurfaceCard
import com.example.ui.components.LabTagChip
import com.example.ui.theme.AILabTheme
import com.example.ui.theme.LabMonoLabel

/**
 * Intuitive visual gauge showing the Standard Target Corpus Volume relative to model parameters:
 * - Left Coral Zone: Too small -> High overfitting risk
 * - Middle Teal Zone: Standard mobile practical volume (0.3x - 5x params)
 * - Right Amber Zone: Too huge -> Single epoch takes very long on phone CPU (with 20x Chinchilla marker)
 */
@Composable
fun CorpusVolumeVisualizerCard(
    diagnosis: CorpusVolumeDiagnosis,
    modifier: Modifier = Modifier,
) {
    val labColors = AILabTheme.labColors
    val zoneColor = when (diagnosis.zone) {
        CorpusVolumeZone.SEVERE_OVERFIT -> labColors.danger
        CorpusVolumeZone.MODERATE_SMALL -> labColors.chartAccent
        CorpusVolumeZone.STANDARD_OPTIMAL -> labColors.positive
        CorpusVolumeZone.EXCESSIVE_DURATION -> labColors.chartAccent
    }
    val zoneBg = when (diagnosis.zone) {
        CorpusVolumeZone.SEVERE_OVERFIT -> labColors.dangerContainer
        CorpusVolumeZone.MODERATE_SMALL -> labColors.warningContainer
        CorpusVolumeZone.STANDARD_OPTIMAL -> labColors.positiveContainer
        CorpusVolumeZone.EXCESSIVE_DURATION -> labColors.warningContainer
    }

    LabSurfaceCard(
        modifier = modifier.testTag("studio_corpus_volume_gauge"),
        borderColor = zoneColor.copy(alpha = 0.45f),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.Analytics,
                    contentDescription = null,
                    tint = zoneColor,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "语料量与过拟合风险仪表",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            LabTagChip(
                text = diagnosis.zone.shortBadge,
                containerColor = zoneBg,
                contentColor = zoneColor,
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Segmented Logarithmic Visual Meter
        val dangerColor = labColors.danger
        val optimalColor = labColors.positive
        val warnColor = labColors.chartAccent
        val inkColor = MaterialTheme.colorScheme.onSurface
        val subInk = MaterialTheme.colorScheme.onSurfaceVariant
        val textMeasurer = rememberTextMeasurer()

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(66.dp),
        ) {
            val w = size.width
            val barTop = 22.dp.toPx()
            val barHeight = 14.dp.toPx()
            val radius = CornerRadius(7.dp.toPx(), 7.dp.toPx())

            val stdStart = (diagnosis.standardZoneStart * w).coerceIn(w * 0.25f, w * 0.6f)
            val stdEnd = (diagnosis.standardZoneEnd * w).coerceIn(stdStart + 32.dp.toPx(), w * 0.85f)

            // 1. Left zone: Overfit Risk (Coral)
            drawRoundRect(
                color = dangerColor.copy(alpha = 0.25f),
                topLeft = Offset(0f, barTop),
                size = Size(stdStart, barHeight),
                cornerRadius = radius,
            )
            // 2. Middle zone: Standard Target Window (Teal)
            drawRect(
                color = optimalColor.copy(alpha = 0.35f),
                topLeft = Offset(stdStart, barTop),
                size = Size(stdEnd - stdStart, barHeight),
            )
            // 3. Right zone: Excessively Long Training Duration (Amber)
            drawRoundRect(
                color = warnColor.copy(alpha = 0.28f),
                topLeft = Offset(stdEnd, barTop),
                size = Size(w - stdEnd, barHeight),
                cornerRadius = radius,
            )

            // Highlight bracket on Standard Zone
            drawRect(
                color = optimalColor,
                topLeft = Offset(stdStart, barTop),
                size = Size(stdEnd - stdStart, barHeight),
                style = Stroke(width = 1.6.dp.toPx()),
            )

            // Zone caption labels below bar
            val labelY = barTop + barHeight + 6.dp.toPx()
            val smallStyle = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Medium, color = subInk)
            val l1 = textMeasurer.measure("极易过拟合", style = smallStyle.copy(color = dangerColor))
            val l2 = textMeasurer.measure("标准推荐区间", style = smallStyle.copy(color = optimalColor))
            val l3 = textMeasurer.measure("时长过长", style = smallStyle.copy(color = warnColor))

            drawText(l1, topLeft = Offset((stdStart / 2f - l1.size.width / 2f).coerceAtLeast(0f), labelY))
            drawText(l2, topLeft = Offset((stdStart + stdEnd) / 2f - l2.size.width / 2f, labelY))
            drawText(
                l3,
                topLeft = Offset(((stdEnd + w) / 2f - l3.size.width / 2f).coerceAtMost(w - l3.size.width), labelY),
            )

            // Current corpus position needle
            val needleX = (diagnosis.gaugePosition * w).coerceIn(8.dp.toPx(), w - 8.dp.toPx())
            drawLine(
                color = zoneColor,
                start = Offset(needleX, 12.dp.toPx()),
                end = Offset(needleX, barTop + barHeight + 2.dp.toPx()),
                strokeWidth = 2.6.dp.toPx(),
                cap = StrokeCap.Round,
            )
            drawCircle(
                color = zoneColor.copy(alpha = 0.25f),
                radius = 9.dp.toPx(),
                center = Offset(needleX, barTop + barHeight / 2f),
            )
            drawCircle(
                color = zoneColor,
                radius = 5.dp.toPx(),
                center = Offset(needleX, barTop + barHeight / 2f),
            )
            drawCircle(
                color = Color.White,
                radius = 2.dp.toPx(),
                center = Offset(needleX, barTop + barHeight / 2f),
            )

            val curTag = textMeasurer.measure(
                text = "当前 ${ModelPresets.formatTokenCount(diagnosis.totalTokens)}",
                style = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Bold, color = inkColor),
            )
            val tagX = (needleX - curTag.size.width / 2f).coerceIn(0f, w - curTag.size.width)
            drawText(curTag, topLeft = Offset(tagX, 0f))
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            LabMetricReadout(
                label = "混合总语料",
                value = ModelPresets.formatTokenCount(diagnosis.totalTokens),
                accentColor = zoneColor,
            )
            LabMetricReadout(
                label = "手机标准参考",
                value = "${ModelPresets.formatTokenCount(diagnosis.standardMinTokens)}+",
                accentColor = labColors.positive,
            )
            LabMetricReadout(
                label = "理论 Chinchilla",
                value = ModelPresets.formatTokenCount(diagnosis.chinchillaStandardTokens),
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Surface(
            shape = MaterialTheme.shapes.small,
            color = zoneBg.copy(alpha = 0.4f),
            border = BorderStroke(1.dp, zoneColor.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = diagnosis.advice,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(10.dp),
            )
        }
    }
}

/**
 * High-contrast dual-curve scientific chart for Train Loss (raw + smoothed) and Val Loss.
 */
@Composable
fun TrainValLossChartCanvas(
    lossHistory: List<LossPoint>,
    valLossHistory: List<ValLossPoint>,
    modifier: Modifier = Modifier,
) {
    val labColors = AILabTheme.labColors
    val trainColor = labColors.chartPrimary
    val valColor = labColors.chartAccent
    val gridColor = labColors.chartGrid
    val subInk = MaterialTheme.colorScheme.onSurfaceVariant
    val textMeasurer = rememberTextMeasurer()

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "实时 Train / Val Loss 双曲线",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LegendDotLabel("Train (平滑)", trainColor)
                LegendDotLabel("Val (验证集)", valColor)
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Surface(
            shape = MaterialTheme.shapes.small,
            color = labColors.codeSurface,
            border = BorderStroke(1.dp, labColors.cardBorder),
            modifier = Modifier
                .fillMaxWidth()
                .height(206.dp)
                .testTag("studio_loss_chart_canvas"),
        ) {
            if (lossHistory.size < 2) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "等待训练迭代记录 Loss 数据点...",
                        style = MaterialTheme.typography.bodySmall,
                        color = subInk,
                    )
                }
            } else {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 36.dp, end = 14.dp, top = 14.dp, bottom = 24.dp),
                ) {
                    val w = size.width
                    val h = size.height

                    val maxStep = (lossHistory.last().step).coerceAtLeast(2).toFloat()
                    val allVals = buildList {
                        lossHistory.forEach {
                            add(it.loss)
                            add(it.smoothedLoss)
                        }
                        valLossHistory.forEach { add(it.valLoss) }
                    }
                    val rawMaxY = (allVals.maxOrNull() ?: 6f)
                    val rawMinY = (allVals.minOrNull() ?: 0f)
                    val maxY = (rawMaxY * 1.08f).coerceAtLeast(1.0f)
                    val minY = (rawMinY * 0.85f).coerceAtLeast(0f)
                    val spanY = (maxY - minY).coerceAtLeast(0.4f)

                    fun mapX(step: Int): Float = ((step.toFloat() / maxStep) * w).coerceIn(0f, w)
                    fun mapY(loss: Float): Float = (h * (1f - ((loss - minY) / spanY))).coerceIn(0f, h)

                    // Horizontal grid & Y labels
                    val yTicks = 4
                    for (i in 0..yTicks) {
                        val frac = i.toFloat() / yTicks
                        val y = h * (1f - frac)
                        val vLabel = minY + spanY * frac
                        drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 1.dp.toPx())
                        val measured = textMeasurer.measure(
                            text = String.format("%.1f", vLabel),
                            style = TextStyle(fontSize = 10.sp, color = subInk),
                        )
                        drawText(measured, topLeft = Offset(-30.dp.toPx(), y - measured.size.height / 2f))
                    }

                    // X axis tick labels
                    listOf(0f, 0.5f, 1f).forEach { fTick ->
                        val stepTick = (maxStep * fTick).toInt()
                        val x = w * fTick
                        val measured = textMeasurer.measure(
                            text = "S$stepTick",
                            style = TextStyle(fontSize = 10.sp, color = subInk),
                        )
                        val drawX = (x - measured.size.width / 2f).coerceIn(0f, w - measured.size.width)
                        drawText(measured, topLeft = Offset(drawX, h + 5.dp.toPx()))
                    }

                    // 1. Faint raw Train Loss fluctuation line
                    val rawPath = Path()
                    lossHistory.forEachIndexed { idx, p ->
                        val x = mapX(p.step)
                        val y = mapY(p.loss)
                        if (idx == 0) rawPath.moveTo(x, y) else rawPath.lineTo(x, y)
                    }
                    drawPath(
                        path = rawPath,
                        color = trainColor.copy(alpha = 0.24f),
                        style = Stroke(width = 1.2.dp.toPx()),
                    )

                    // 2. Bold smoothed Train Loss line
                    val smoothPath = Path()
                    lossHistory.forEachIndexed { idx, p ->
                        val x = mapX(p.step)
                        val y = mapY(p.smoothedLoss)
                        if (idx == 0) smoothPath.moveTo(x, y) else smoothPath.lineTo(x, y)
                    }
                    drawPath(
                        path = smoothPath,
                        color = trainColor,
                        style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round),
                    )

                    // 3. Crisp Validation Loss (Val Loss) curve + dots
                    if (valLossHistory.isNotEmpty()) {
                        val valPath = Path()
                        valLossHistory.forEachIndexed { idx, vp ->
                            val x = mapX(vp.step)
                            val y = mapY(vp.valLoss)
                            if (idx == 0) valPath.moveTo(x, y) else valPath.lineTo(x, y)
                        }
                        if (valLossHistory.size >= 2) {
                            drawPath(
                                path = valPath,
                                color = valColor,
                                style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round),
                            )
                        }
                        valLossHistory.forEach { vp ->
                            drawCircle(
                                color = valColor,
                                radius = 3.dp.toPx(),
                                center = Offset(mapX(vp.step), mapY(vp.valLoss)),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LayerGradNormChart(
    layerGradNorms: List<Float>,
    globalGradNorm: Float,
    modifier: Modifier = Modifier,
) {
    val labColors = AILabTheme.labColors
    val maxNorm = (layerGradNorms.maxOrNull() ?: 1f).coerceAtLeast(0.5f)

    LabSurfaceCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "各层梯度范数监控 (Grad Norm)",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            LabTagChip(
                text = String.format("Global %.2f", globalGradNorm),
                containerColor = if (globalGradNorm > 2.5f) labColors.warningContainer else MaterialTheme.colorScheme.surfaceVariant,
                contentColor = if (globalGradNorm > 2.5f) labColors.chartAccent else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        if (layerGradNorms.isEmpty()) {
            Text(
                text = "训练启动后将实时监测每个 Transformer Block 的梯度稳定性",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                layerGradNorms.forEachIndexed { idx, norm ->
                    val frac = (norm / maxNorm).coerceIn(0.04f, 1f)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "Block $idx",
                            style = LabMonoLabel,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(58.dp),
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(10.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(frac)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(labColors.chartSecondary),
                            )
                        }
                        Text(
                            text = String.format("%.3f", norm),
                            style = LabMonoLabel,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.width(48.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendDotLabel(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color),
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
