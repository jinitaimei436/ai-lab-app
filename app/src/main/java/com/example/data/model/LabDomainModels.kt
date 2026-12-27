package com.example.data.model

import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * Specification for one of the 6 interactive theory modules in Principle Lab.
 */
data class ExperimentLessonSpec(
    val id: String,
    val code: String,
    val title: String,
    val subtitle: String,
    val conceptTag: String,
    val estimatedMinutes: Int,
    val keyTakeaway: String,
)

object LabCurriculum {
    val lessons: List<ExperimentLessonSpec> = listOf(
        ExperimentLessonSpec(
            id = "exp_01_tokenization",
            code = "EXP-01",
            title = "文本分词实验室",
            subtitle = "汉字如何拆解为数字 ID，亲手步进演示 BPE 高频合并",
            conceptTag = "Tokenization & BPE",
            estimatedMinutes = 3,
            keyTakeaway = "模型读不懂汉字本身，只能处理词表映射后的整数 Token 序列。",
        ),
        ExperimentLessonSpec(
            id = "exp_02_embedding",
            code = "EXP-02",
            title = "词向量与位置编码",
            subtitle = "在 2D 语义星图测算余弦相似度，体验词序信息的重要性",
            conceptTag = "Embedding & PosEnc",
            estimatedMinutes = 4,
            keyTakeaway = "语义相近的词在向量空间彼此靠近，位置编码让模型分辨语序。",
        ),
        ExperimentLessonSpec(
            id = "exp_03_attention",
            code = "EXP-03",
            title = "自注意力热力图",
            subtitle = "点选诗句单字查看词间关联权重，切换多头与因果掩码",
            conceptTag = "Self-Attention",
            estimatedMinutes = 5,
            keyTakeaway = "注意力机制动态决定每个字应从上文哪些词中提取上下文线索。",
        ),
        ExperimentLessonSpec(
            id = "exp_04_loss",
            code = "EXP-04",
            title = "预测概率与交叉熵 Loss",
            subtitle = "调节 Temperature 重塑候选概率分布，直观感受 -ln(p) 惩罚",
            conceptTag = "Softmax & Loss",
            estimatedMinutes = 4,
            keyTakeaway = "交叉熵 Loss 严厉惩罚“高自信猜错”，驱动模型校准下一个字的概率。",
        ),
        ExperimentLessonSpec(
            id = "exp_05_gradient",
            code = "EXP-05",
            title = "反向传播与梯度下降",
            subtitle = "在 2D 损失等高线地形对比不同学习率，运行 3 秒微型过拟合",
            conceptTag = "Backprop & LR",
            estimatedMinutes = 5,
            keyTakeaway = "梯度指明下降方向，学习率决定步幅：过小龟速，过大震荡发散。",
        ),
        ExperimentLessonSpec(
            id = "exp_06_decoding",
            code = "EXP-06",
            title = "自回归解码沙盒",
            subtitle = "逐字步进生成文本，观察上下文滑窗、Top-K 截断与抽签过程",
            conceptTag = "Decoding & Sampling",
            estimatedMinutes = 4,
            keyTakeaway = "每次只预测并追加一个字，再把新字拼回上文循环生成整段话。",
        ),
    )
}

/**
 * Parameter breakdown for a Decoder-only Transformer (GPT-style) architecture.
 */
data class TransformerParamBreakdown(
    val embeddingParams: Long,
    val attentionParams: Long,
    val ffnParams: Long,
    val normParams: Long,
    val lmHeadParams: Long,
) {
    val totalParams: Long
        get() = embeddingParams + attentionParams + ffnParams + normParams + lmHeadParams

    /** Weight file size in bytes (Float32 = 4 bytes per parameter). */
    val weightBytes: Long
        get() = totalParams * 4L

    /** Peak training RAM estimate in MB (weights + grads + AdamW m & v = 16 bytes/param + activations). */
    val estimatedTrainingMemoryMb: Double
        get() = (totalParams * 16.0) / (1024.0 * 1024.0) + 6.0
}

/**
 * Preset architectures calibrated to 1.0M, 1.5M, and 2.0M parameter bands on Chinese corpora.
 */
data class ModelArchitecturePreset(
    val id: String,
    val name: String,
    val badge: String,
    val description: String,
    val dModel: Int,
    val nLayers: Int,
    val nHeads: Int,
    val contextLen: Int,
    val defaultLearningRate: Float,
    val defaultSteps: Int,
) {
    val dFf: Int get() = dModel * 4
}

object ModelPresets {
    val all: List<ModelArchitecturePreset> = listOf(
        ModelArchitecturePreset(
            id = "preset_1m",
            name = "1.0M 闪电实验版",
            badge = "推荐入门",
            description = "收敛速度最快，适合几十秒快速验证或搭配大语料进行 30 分钟长时精训",
            dModel = 128,
            nLayers = 4,
            nHeads = 4,
            contextLen = 48,
            defaultLearningRate = 3e-3f,
            defaultSteps = 400,
        ),
        ModelArchitecturePreset(
            id = "preset_1_5m",
            name = "1.5M 平衡进阶版",
            badge = "推荐平衡",
            description = "更宽的隐藏表征维度，兼顾长句记忆力与移动端持续训练吞吐速度",
            dModel = 160,
            nLayers = 4,
            nHeads = 4,
            contextLen = 48,
            defaultLearningRate = 2.5e-3f,
            defaultSteps = 600,
        ),
        ModelArchitecturePreset(
            id = "preset_2m",
            name = "2.0M 深度探索版",
            badge = "深度结构",
            description = "6 头注意力 + 192 维隐藏层，适合配合百万字级混合语料深度训练",
            dModel = 192,
            nLayers = 4,
            nHeads = 6,
            contextLen = 48,
            defaultLearningRate = 2e-3f,
            defaultSteps = 800,
        ),
    )

    fun calculateParamBreakdown(
        vocabSize: Int,
        dModel: Int,
        nLayers: Int,
        contextLen: Int,
        dFf: Int = dModel * 4,
    ): TransformerParamBreakdown {
        val v = vocabSize.coerceAtLeast(16).toLong()
        val d = dModel.toLong()
        val l = nLayers.toLong()
        val t = contextLen.toLong()
        val f = dFf.toLong()

        val emb = v * d + t * d
        val attn = l * (4L * d * d)
        val ffn = l * (2L * d * f + f + d)
        val norm = l * (2L * d) + d
        val lmHead = d * v + v

        return TransformerParamBreakdown(
            embeddingParams = emb,
            attentionParams = attn,
            ffnParams = ffn,
            normParams = norm,
            lmHeadParams = lmHead,
        )
    }

    fun formatParamCount(params: Long): String {
        return when {
            params >= 1_000_000L -> String.format("%.2fM", params / 1_000_000.0)
            params >= 1_000L -> String.format("%.1fK", params / 1_000.0)
            else -> params.toString()
        }
    }

    fun formatTokenCount(tokens: Long): String {
        return when {
            tokens >= 10_000_000L -> String.format("%.1fM 字", tokens / 1_000_000.0)
            tokens >= 1_000_000L -> String.format("%.2fM 字", tokens / 1_000_000.0)
            tokens >= 10_000L -> String.format("%.1f 万字", tokens / 10_000.0)
            else -> "$tokens 字"
        }
    }

    fun formatByteSize(bytes: Long): String {
        val kb = 1024.0
        val mb = kb * 1024.0
        return when {
            bytes >= mb -> String.format("%.2f MB", bytes / mb)
            bytes >= kb -> String.format("%.1f KB", bytes / kb)
            else -> "${bytes.coerceAtLeast(0L)} B"
        }
    }

    fun validHeadCountsFor(dModel: Int): List<Int> {
        return listOf(2, 4, 6, 8).filter { dModel % it == 0 }
    }

    fun nearestValidHeads(dModel: Int, requested: Int): Int {
        val valid = validHeadCountsFor(dModel)
        if (valid.isEmpty()) return 1
        return valid.minByOrNull { kotlin.math.abs(it - requested) } ?: valid.first()
    }
}

/**
 * Modular multi-corpus mixing strategy.
 */
enum class CorpusMixStrategy(
    val title: String,
    val description: String,
) {
    WEIGHTED_SAMPLING(
        title = "按权重动态采样",
        description = "每个训练步严格按配比概率从不同语料模块抽样，无需复制文本，最省内存且支持大文件。",
    ),
    INTERLEAVED_SHUFFLE(
        title = "段落交错打乱",
        description = "按配比将多个语料模块的段落交错混合并打乱顺序，兼顾风格均匀性与验证集均衡切分。",
    ),
    CONCATENATE(
        title = "顺序拼接",
        description = "将选中的语料模块按原序拼接为一个连续语料流进行训练。",
    ),
}

enum class CorpusVolumeZone(
    val label: String,
    val shortBadge: String,
) {
    SEVERE_OVERFIT("极易导致过拟合", "严重偏少 · 易过拟合"),
    MODERATE_SMALL("偏向风格拟合", "略少 · 易局部过拟合"),
    STANDARD_OPTIMAL("标准推荐语料量", "标准实用区间"),
    EXCESSIVE_DURATION("单轮训练时长过长", "语料过大 · 耗时较长"),
}

/**
 * Visual diagnostic report for the Corpus Volume Gauge in Training Studio.
 */
data class CorpusVolumeDiagnosis(
    val totalTokens: Long,
    val modelParams: Long,
    val ratioTokensPerParam: Double,
    /** Practical mobile standard lower bound (~0.5x params, e.g., 50万字 for 1M). */
    val standardMinTokens: Long,
    /** Chinchilla-inspired reference (~20x params, e.g., 20M tokens for 1M). */
    val chinchillaStandardTokens: Long,
    /** Upper bound where 1 full epoch on a phone CPU exceeds ~60-90 minutes (~8x params on mobile). */
    val mobileComfortMaxTokens: Long,
    val zone: CorpusVolumeZone,
    /** Normalized [0f..1f] log-scale position on the visual volume meter. */
    val gaugePosition: Float,
    /** Normalized [0f..1f] log-scale position of the standard target window start/end. */
    val standardZoneStart: Float,
    val standardZoneEnd: Float,
    val estimatedSingleEpochMinutes: Double,
    val advice: String,
)

object ChinchillaVolumeAnalyzer {

    /**
     * Evaluates the combined corpus token count against the active model parameter count N,
     * computing both Chinchilla theoretical optimality (20x N) and mobile 30-60 min practicality.
     */
    fun analyze(
        totalTokens: Long,
        modelParams: Long,
    ): CorpusVolumeDiagnosis {
        val n = modelParams.coerceAtLeast(100_000L)
        val d = totalTokens.coerceAtLeast(0L)
        val ratio = d.toDouble() / n.toDouble()

        // Practical mobile multi-epoch sweet spot: 0.3x N to 5.0x N (e.g., 30万 ~ 500万字 for 1M)
        // Theoretical Chinchilla single-epoch optimum: 20x N (e.g., 2000万字 for 1M)
        val stdMin = (n * 0.3).roundToLong()
        val mobileComfortMax = (n * 5.0).roundToLong()
        val chinchillaRef = n * 20L

        // Estimate mobile CPU training throughput (~350 tokens/sec for 1M model, scaling inversely with N)
        val estTokensPerSec = (380.0 * (1_000_000.0 / n.toDouble())).coerceIn(90.0, 600.0)
        val singleEpochMinutes = (d.toDouble() / estTokensPerSec) / 60.0

        val zone = when {
            ratio < 0.05 -> CorpusVolumeZone.SEVERE_OVERFIT
            ratio < 0.30 -> CorpusVolumeZone.MODERATE_SMALL
            ratio <= 5.0 -> CorpusVolumeZone.STANDARD_OPTIMAL
            else -> CorpusVolumeZone.EXCESSIVE_DURATION
        }

        // Map token/param ratio on a clean log10 scale from 0.001x to 50x -> [0, 1]
        val logMin = ln(0.001)
        val logMax = ln(50.0)
        fun ratioToGauge(r: Double): Float {
            val clamped = r.coerceIn(0.001, 50.0)
            return ((ln(clamped) - logMin) / (logMax - logMin)).toFloat().coerceIn(0f, 1f)
        }

        val advice = when (zone) {
            CorpusVolumeZone.SEVERE_OVERFIT ->
                "当前语料量（${ModelPresets.formatTokenCount(d)}）远低于标准参考区间，极易导致过拟合（模型会背诵原文，Val Loss 回升）。适合 1 分钟快速演示，如需泛化请导入或混合更多语料文件。"
            CorpusVolumeZone.MODERATE_SMALL ->
                "语料量处于轻度偏小区间，适合快速风格拟合；建议混合多份语料达到 ${ModelPresets.formatTokenCount(stdMin)} 以上以降低过拟合风险。"
            CorpusVolumeZone.STANDARD_OPTIMAL ->
                "语料量落入移动端标准推荐区间（${ModelPresets.formatTokenCount(stdMin)}–${ModelPresets.formatTokenCount(mobileComfortMax)}）！兼顾泛化质量与手机 30–60 分钟实战训练时长（理论 Chinchilla 单轮基准为 20×N ≈ ${ModelPresets.formatTokenCount(chinchillaRef)}）。"
            CorpusVolumeZone.EXCESSIVE_DURATION ->
                "语料量非常充足（接近或超过 Chinchilla 基准），但在手机 CPU 上跑完 1 整轮预计需要约 ${singleEpochMinutes.roundToInt()} 分钟，训练时长过长。建议分多次断点续训，或按需调低步数。"
        }

        return CorpusVolumeDiagnosis(
            totalTokens = d,
            modelParams = n,
            ratioTokensPerParam = ratio,
            standardMinTokens = stdMin,
            chinchillaStandardTokens = chinchillaRef,
            mobileComfortMaxTokens = mobileComfortMax,
            zone = zone,
            gaugePosition = ratioToGauge(ratio),
            standardZoneStart = ratioToGauge(0.30),
            standardZoneEnd = ratioToGauge(5.0),
            estimatedSingleEpochMinutes = singleEpochMinutes,
            advice = advice,
        )
    }

    fun estimateDurationForSteps(
        targetSteps: Int,
        contextLen: Int,
        modelParams: Long,
    ): String {
        val n = modelParams.coerceAtLeast(100_000L)
        val estTokensPerSec = (380.0 * (1_000_000.0 / n.toDouble())).coerceIn(90.0, 600.0)
        val totalTokensToProcess = targetSteps.toDouble() * contextLen.toDouble()
        val seconds = (totalTokensToProcess / estTokensPerSec).roundToLong().coerceAtLeast(1L)
        return when {
            seconds >= 3600L -> String.format("约 %.1f 小时", seconds / 3600.0)
            seconds >= 60L -> "约 ${(seconds / 60L)} 分 ${(seconds % 60L)} 秒"
            else -> "约 ${seconds} 秒"
        }
    }
}

data class LossPoint(
    val step: Int,
    val loss: Float,
    val smoothedLoss: Float,
)

data class ValLossPoint(
    val step: Int,
    val valLoss: Float,
)

data class TrainingSnapshot(
    val step: Int,
    val loss: Float,
    val sampleText: String,
)

enum class TrainingStatus(val label: String) {
    IDLE("未开始"),
    TRAINING("训练中"),
    PAUSED("已暂停"),
    COMPLETED("已完成"),
}

fun formatDurationMillis(millis: Long): String {
    val totalSec = (millis / 1000.0).roundToLong().coerceAtLeast(0L)
    val hr = totalSec / 3600
    val min = (totalSec % 3600) / 60
    val sec = totalSec % 60
    return when {
        hr > 0 -> "${hr}时${min}分${sec}秒"
        min > 0 -> "${min}分${sec}秒"
        else -> "${sec}秒"
    }
}
