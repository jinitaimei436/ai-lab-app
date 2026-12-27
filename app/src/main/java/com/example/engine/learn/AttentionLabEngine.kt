package com.example.engine.learn

import kotlin.math.exp
import kotlin.math.sqrt

enum class AttentionHeadRole(
    val shortName: String,
    val title: String,
    val description: String,
) {
    SEMANTIC(
        shortName = "Head 1",
        title = "语义指代头",
        description = "跨越距离寻找与当前字语义紧密相关的实体或意象（如“它→猫”、“霜→月”、“伞→雨”）。",
    ),
    LOCAL_NEIGHBOR(
        shortName = "Head 2",
        title = "局部相邻头",
        description = "重点聚焦紧挨着的前一个词元，负责捕捉双字词搭配与局部语法连续性。",
    ),
    ANCHOR(
        shortName = "Head 3",
        title = "主题锚点头",
        description = "类似真实大模型中的 Attention Sink，将部分注意力稳定锚定在句首主题字上。",
    ),
    SYMMETRY(
        shortName = "Head 4",
        title = "韵律结构头",
        description = "关注逗号分隔的平行对称位置，帮助模型对齐古诗对仗与前后句结构。",
    ),
}

data class AttentionPresetSentence(
    val id: String,
    val label: String,
    val tokens: List<String>,
    val defaultQueryIndex: Int,
    /** Explicit semantic affinity pairs (queryIndex, keyIndex) -> bonus logit. */
    val semanticLinks: Map<Pair<Int, Int>, Float>,
)

data class AttentionComputationResult(
    val tokens: List<String>,
    /** N x N normalized attention weights: matrix[queryIdx][keyIdx]. */
    val weights: Array<FloatArray>,
    /** Whether causal masking zeroed future positions (keyIdx > queryIdx). */
    val causalMaskEnabled: Boolean,
)

/**
 * Real Scaled Dot-Product Self-Attention engine for EXP-03:
 * Attention(Q, K) = softmax((Q · K^T) / sqrt(d_k) + M_causal).
 */
object AttentionLabEngine {

    val presets: List<AttentionPresetSentence> = listOf(
        AttentionPresetSentence(
            id = "poem",
            label = "唐诗意象",
            tokens = listOf("床", "前", "明", "月", "光", "，", "疑", "是", "地", "上", "霜"),
            defaultQueryIndex = 10, // "霜"
            semanticLinks = mapOf(
                (10 to 3) to 3.4f, // 霜 -> 月
                (10 to 4) to 2.5f, // 霜 -> 光
                (10 to 8) to 1.8f, // 霜 -> 地
                (4 to 3) to 3.0f,  // 光 -> 月
                (4 to 2) to 2.2f,  // 光 -> 明
                (8 to 0) to 2.2f,  // 地 -> 床
                (6 to 4) to 2.0f,  // 疑 -> 光
            ),
        ),
        AttentionPresetSentence(
            id = "coref",
            label = "代词指代",
            tokens = listOf("小", "明", "抱", "着", "小", "猫", "，", "它", "很", "开", "心"),
            defaultQueryIndex = 7, // "它"
            semanticLinks = mapOf(
                (7 to 5) to 3.8f,  // 它 -> 猫
                (7 to 4) to 2.1f,  // 它 -> 小
                (10 to 9) to 2.8f, // 心 -> 开
                (10 to 7) to 2.4f, // 心 -> 它
                (9 to 7) to 2.4f,  // 开 -> 它
                (5 to 2) to 2.2f,  // 猫 -> 抱
                (2 to 1) to 2.6f,  // 抱 -> 明
            ),
        ),
        AttentionPresetSentence(
            id = "cause",
            label = "因果关联",
            tokens = listOf("今", "天", "下", "大", "雨", "，", "记", "得", "带", "雨", "伞"),
            defaultQueryIndex = 10, // "伞"
            semanticLinks = mapOf(
                (10 to 4) to 3.5f, // 伞 -> 雨(前)
                (10 to 9) to 3.0f, // 伞 -> 雨(近)
                (10 to 8) to 2.0f, // 伞 -> 带
                (9 to 4) to 3.1f,  // 雨 -> 雨
                (8 to 4) to 2.4f,  // 带 -> 雨
                (4 to 2) to 2.3f,  // 雨 -> 下
                (4 to 3) to 2.0f,  // 雨 -> 大
            ),
        ),
    )

    fun computeAttention(
        preset: AttentionPresetSentence,
        head: AttentionHeadRole,
        causalMask: Boolean,
    ): AttentionComputationResult {
        val n = preset.tokens.size
        val dK = 4
        val scale = sqrt(dK.toFloat())

        // Build deterministic low-dim Q and K vectors per token and head
        val q = Array(n) { FloatArray(dK) }
        val k = Array(n) { FloatArray(dK) }
        for (i in 0 until n) {
            val tok = preset.tokens[i]
            val h = tok.hashCode()
            val isPunct = tok == "，" || tok == "。"
            for (d in 0 until dK) {
                val base = ((h shr (d * 3)) and 0x7) / 7f - 0.5f
                q[i][d] = if (isPunct) 0.1f else base * 1.2f
                k[i][d] = if (isPunct) 0.1f else base * 1.2f
            }
        }

        val weights = Array(n) { FloatArray(n) }

        for (i in 0 until n) {
            val logits = FloatArray(n)
            var maxLogit = Float.NEGATIVE_INFINITY
            for (j in 0 until n) {
                if (causalMask && j > i) {
                    logits[j] = Float.NEGATIVE_INFINITY
                    continue
                }
                // Dot product Q_i · K_j / sqrt(d_k)
                var dot = 0f
                for (d in 0 until dK) {
                    dot += q[i][d] * k[j][d]
                }
                var score = dot / scale

                // Add head-specific structural projections
                score += when (head) {
                    AttentionHeadRole.SEMANTIC -> {
                        val direct = preset.semanticLinks[i to j] ?: 0f
                        val reverse = if (!causalMask) (preset.semanticLinks[j to i] ?: 0f) * 0.7f else 0f
                        val selfBias = if (i == j) 0.9f else 0f
                        val sameChar = if (i != j && preset.tokens[i] == preset.tokens[j]) 1.6f else 0f
                        direct + reverse + selfBias + sameChar
                    }
                    AttentionHeadRole.LOCAL_NEIGHBOR -> {
                        val dist = kotlin.math.abs(i - j)
                        when {
                            j == i - 1 -> 3.4f
                            j == i -> 1.6f
                            dist == 1 && !causalMask -> 2.1f
                            dist == 2 -> 0.8f
                            else -> -0.6f * dist.coerceAtMost(5)
                        }
                    }
                    AttentionHeadRole.ANCHOR -> {
                        when {
                            j == 0 -> 3.0f
                            j == 1 -> 1.8f
                            j == i -> 1.4f
                            else -> 0.1f
                        }
                    }
                    AttentionHeadRole.SYMMETRY -> {
                        val half = n / 2 + 1
                        val mirrored = kotlin.math.abs(kotlin.math.abs(i - j) - half)
                        when {
                            mirrored == 0 && i != j -> 3.2f
                            mirrored == 1 && i != j -> 1.5f
                            i == j -> 1.1f
                            else -> 0.0f
                        }
                    }
                }

                // Slightly suppress comma punctuation as key unless queried directly
                if ((preset.tokens[j] == "，" || preset.tokens[j] == "。") && i != j) {
                    score -= 1.2f
                }

                logits[j] = score
                if (score > maxLogit) maxLogit = score
            }

            // Numerically stable Softmax across valid keys
            var sumExp = 0.0
            for (j in 0 until n) {
                if (logits[j] == Float.NEGATIVE_INFINITY) {
                    weights[i][j] = 0f
                } else {
                    val e = exp((logits[j] - maxLogit).toDouble())
                    weights[i][j] = e.toFloat()
                    sumExp += e
                }
            }
            if (sumExp > 0.0) {
                for (j in 0 until n) {
                    weights[i][j] = (weights[i][j] / sumExp).toFloat()
                }
            }
        }

        return AttentionComputationResult(
            tokens = preset.tokens,
            weights = weights,
            causalMaskEnabled = causalMask,
        )
    }
}
