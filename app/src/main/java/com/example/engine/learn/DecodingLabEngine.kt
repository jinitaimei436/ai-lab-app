package com.example.engine.learn

import kotlin.math.exp
import kotlin.random.Random

data class DecodingCandidate(
    val token: String,
    val rawLogit: Float,
    val baseProb: Float,
    val keptByTopK: Boolean,
    val samplingProb: Float,
)

data class GeneratedTokenTrace(
    val step: Int,
    val token: String,
    val sampledProb: Float,
    val rankInTopK: Int,
)

data class DecodingPromptPreset(
    val id: String,
    val label: String,
    val initialTokens: List<String>,
)

/**
 * Interactive step-by-step Autoregressive Decoding & Top-K / Temperature sampling engine for EXP-06.
 */
object DecodingLabEngine {

    val presets: List<DecodingPromptPreset> = listOf(
        DecodingPromptPreset(
            id = "poem",
            label = "唐诗续写",
            initialTokens = listOf("明", "月", "照"),
        ),
        DecodingPromptPreset(
            id = "wuxia",
            label = "武侠短句",
            initialTokens = listOf("剑", "客", "踏"),
        ),
        DecodingPromptPreset(
            id = "ailab",
            label = "AI 科普",
            initialTokens = listOf("模", "型", "正"),
        ),
    )

    // Contextual next-token logit tables conditioned on the latest token + style domain
    private val transitionsByDomain: Map<String, Map<String, List<Pair<String, Float>>>> = mapOf(
        "poem" to mapOf(
            "照" to listOf("高" to 3.8f, "青" to 3.4f, "寒" to 3.0f, "孤" to 2.5f, "故" to 2.1f, "晚" to 1.4f),
            "高" to listOf("楼" to 4.1f, "山" to 3.2f, "台" to 2.4f, "峰" to 1.9f, "秋" to 1.2f, "云" to 0.7f),
            "青" to listOf("山" to 3.9f, "苔" to 3.1f, "松" to 2.7f, "衫" to 2.0f, "天" to 1.5f, "风" to 0.9f),
            "寒" to listOf("江" to 3.8f, "山" to 3.2f, "霜" to 2.8f, "梅" to 2.3f, "风" to 1.7f, "雪" to 1.2f),
            "孤" to listOf("舟" to 4.0f, "帆" to 3.4f, "城" to 2.6f, "雁" to 2.2f, "影" to 1.7f, "灯" to 1.1f),
            "故" to listOf("乡" to 4.2f, "人" to 3.5f, "园" to 2.5f, "城" to 1.9f, "道" to 1.2f, "梦" to 0.8f),
            "楼" to listOf("，" to 4.4f, "头" to 2.5f, "外" to 2.1f, "台" to 1.6f, "前" to 1.3f, "远" to 0.8f),
            "山" to listOf("，" to 4.2f, "远" to 2.7f, "中" to 2.3f, "色" to 1.8f, "深" to 1.4f, "雪" to 0.9f),
            "江" to listOf("，" to 4.1f, "雪" to 3.0f, "月" to 2.5f, "水" to 2.0f, "畔" to 1.5f, "流" to 1.0f),
            "舟" to listOf("，" to 4.0f, "渡" to 2.9f, "泊" to 2.4f, "远" to 1.8f, "影" to 1.3f, "寒" to 0.8f),
            "乡" to listOf("，" to 4.2f, "月" to 2.8f, "梦" to 2.2f, "路" to 1.7f, "远" to 1.2f, "情" to 0.7f),
            "，" to listOf("清" to 3.7f, "秋" to 3.3f, "春" to 2.9f, "微" to 2.4f, "远" to 2.0f, "夜" to 1.6f),
            "清" to listOf("风" to 4.3f, "波" to 2.9f, "霜" to 2.3f, "秋" to 1.8f, "辉" to 1.4f, "夜" to 0.9f),
            "秋" to listOf("风" to 3.8f, "月" to 3.3f, "色" to 2.6f, "霜" to 2.1f, "夜" to 1.5f, "云" to 1.0f),
            "春" to listOf("风" to 4.1f, "晓" to 3.1f, "雨" to 2.8f, "花" to 2.2f, "烟" to 1.7f, "水" to 1.1f),
            "风" to listOf("拂" to 3.6f, "吹" to 3.2f, "入" to 2.8f, "动" to 2.2f, "起" to 1.7f, "送" to 1.2f),
            "拂" to listOf("翠" to 3.7f, "白" to 3.1f, "杨" to 2.7f, "青" to 2.2f, "寒" to 1.6f, "秋" to 1.0f),
            "吹" to listOf("白" to 3.5f, "翠" to 3.0f, "花" to 2.6f, "江" to 2.1f, "千" to 1.6f, "落" to 1.2f),
            "翠" to listOf("柳" to 4.3f, "竹" to 3.3f, "山" to 2.4f, "微" to 1.8f, "色" to 1.2f, "松" to 0.7f),
            "柳" to listOf("。" to 4.5f, "色" to 2.4f, "影" to 2.0f, "青" to 1.5f, "烟" to 1.1f, "风" to 0.6f),
        ),
        "wuxia" to mapOf(
            "踏" to listOf("月" to 3.9f, "雪" to 3.4f, "风" to 2.9f, "云" to 2.4f, "霜" to 1.8f, "夜" to 1.3f),
            "月" to listOf("而" to 3.9f, "行" to 3.1f, "色" to 2.5f, "下" to 2.0f, "影" to 1.4f, "寒" to 0.9f),
            "雪" to listOf("而" to 3.7f, "行" to 3.2f, "夜" to 2.6f, "落" to 2.0f, "峰" to 1.5f, "寒" to 1.0f),
            "而" to listOf("来" to 4.3f, "去" to 3.2f, "立" to 2.5f, "起" to 2.0f, "笑" to 1.4f, "行" to 0.9f),
            "来" to listOf("，" to 4.3f, "时" to 2.6f, "去" to 2.1f, "势" to 1.6f, "风" to 1.1f, "客" to 0.7f),
            "，" to listOf("长" to 3.7f, "剑" to 3.4f, "一" to 3.0f, "寒" to 2.5f, "轻" to 2.0f, "清" to 1.5f),
            "长" to listOf("剑" to 4.2f, "啸" to 3.4f, "风" to 2.5f, "空" to 1.9f, "衫" to 1.3f, "夜" to 0.8f),
            "剑" to listOf("气" to 3.9f, "光" to 3.5f, "意" to 2.8f, "出" to 2.3f, "鸣" to 1.8f, "影" to 1.2f),
            "气" to listOf("如" to 3.9f, "纵" to 3.3f, "凌" to 2.6f, "寒" to 2.0f, "动" to 1.4f, "生" to 0.9f),
            "如" to listOf("霜" to 3.8f, "虹" to 3.4f, "雪" to 3.0f, "龙" to 2.4f, "风" to 1.8f, "电" to 1.2f),
            "霜" to listOf("。" to 4.3f, "雪" to 2.5f, "寒" to 2.0f, "夜" to 1.5f, "风" to 1.0f, "刃" to 0.6f),
            "虹" to listOf("。" to 4.4f, "光" to 2.4f, "影" to 1.9f, "起" to 1.4f, "鸣" to 1.0f, "散" to 0.6f),
        ),
        "ailab" to mapOf(
            "正" to listOf("在" to 4.2f, "确" to 2.8f, "向" to 2.2f, "常" to 1.7f, "式" to 1.2f, "步" to 0.8f),
            "在" to listOf("学" to 3.8f, "计" to 3.4f, "预" to 3.0f, "更" to 2.5f, "收" to 2.0f, "生" to 1.5f),
            "学" to listOf("习" to 4.4f, "会" to 2.9f, "理" to 2.1f, "语" to 1.6f, "规" to 1.2f, "数" to 0.7f),
            "习" to listOf("语" to 3.7f, "规" to 3.2f, "上" to 2.7f, "词" to 2.2f, "文" to 1.6f, "参" to 1.1f),
            "计" to listOf("算" to 4.4f, "量" to 2.4f, "出" to 2.1f, "步" to 1.5f, "分" to 1.0f, "梯" to 0.6f),
            "算" to listOf("梯" to 3.8f, "注" to 3.4f, "概" to 2.9f, "损" to 2.4f, "权" to 1.8f, "向" to 1.2f),
            "预" to listOf("测" to 4.4f, "估" to 2.7f, "判" to 2.1f, "先" to 1.6f, "留" to 1.0f, "见" to 0.6f),
            "测" to listOf("下" to 4.0f, "词" to 3.2f, "概" to 2.6f, "文" to 1.9f, "每" to 1.4f, "新" to 0.9f),
            "语" to listOf("言" to 4.2f, "义" to 3.4f, "序" to 2.6f, "料" to 2.2f, "句" to 1.6f, "法" to 1.1f),
            "言" to listOf("规" to 3.7f, "模" to 3.2f, "脉" to 2.4f, "结" to 1.9f, "。" to 1.6f, "力" to 1.0f),
            "规" to listOf("律" to 4.4f, "则" to 3.0f, "模" to 2.2f, "范" to 1.6f, "划" to 1.1f, "整" to 0.6f),
            "律" to listOf("，" to 3.9f, "。" to 3.5f, "并" to 2.4f, "与" to 1.8f, "来" to 1.2f, "中" to 0.7f),
            "下" to listOf("一" to 4.3f, "个" to 3.3f, "文" to 2.4f, "降" to 1.9f, "步" to 1.4f, "层" to 0.9f),
            "一" to listOf("个" to 4.1f, "字" to 3.6f, "步" to 2.8f, "词" to 2.2f, "轮" to 1.6f, "层" to 1.1f),
            "个" to listOf("字" to 4.1f, "词" to 3.4f, "参" to 2.4f, "阶" to 1.8f, "步" to 1.3f, "层" to 0.8f),
            "字" to listOf("。" to 4.2f, "，" to 3.2f, "的" to 2.6f, "符" to 2.0f, "元" to 1.5f, "段" to 0.9f),
        ),
    )

    private val fallbackTransitions: Map<String, List<Pair<String, Float>>> = mapOf(
        "poem" to listOf("明" to 3.4f, "月" to 3.1f, "清" to 2.8f, "风" to 2.5f, "山" to 2.0f, "。" to 1.6f),
        "wuxia" to listOf("风" to 3.4f, "剑" to 3.1f, "影" to 2.7f, "寒" to 2.3f, "笑" to 1.9f, "。" to 1.5f),
        "ailab" to listOf("参" to 3.4f, "数" to 3.0f, "收" to 2.7f, "敛" to 2.3f, "中" to 1.9f, "。" to 1.6f),
    )

    fun computeCandidates(
        presetId: String,
        currentTokens: List<String>,
        temperature: Float,
        topK: Int,
        greedyMode: Boolean,
    ): List<DecodingCandidate> {
        val lastTok = currentTokens.lastOrNull().orEmpty()
        val domainMap = transitionsByDomain[presetId].orEmpty()
        val rawPairs = domainMap[lastTok]
            ?: fallbackTransitions[presetId]
            ?: listOf("的" to 3.2f, "是" to 2.8f, "在" to 2.4f, "中" to 1.9f, "。" to 1.4f, "了" to 1.0f)

        val effectiveT = if (greedyMode) 0.1f else temperature.coerceIn(0.15f, 2.0f)
        val effectiveK = if (greedyMode) 1 else topK.coerceIn(1, rawPairs.size)

        // Base temperature-scaled softmax over all candidates
        val scaled = rawPairs.map { it.second / effectiveT }
        val maxVal = scaled.maxOrNull() ?: 0f
        val exps = scaled.map { exp((it - maxVal).toDouble()) }
        val sumAll = exps.sum().coerceAtLeast(1e-12)

        val sorted = rawPairs.mapIndexed { idx, (tok, logit) ->
            Triple(tok, logit, (exps[idx] / sumAll).toFloat())
        }.sortedByDescending { it.third }

        // Top-K filter & re-normalization
        val keptSum = sorted.take(effectiveK).sumOf { it.third.toDouble() }.coerceAtLeast(1e-12)

        return sorted.mapIndexed { rank, (tok, logit, baseProb) ->
            val kept = rank < effectiveK
            DecodingCandidate(
                token = tok,
                rawLogit = logit,
                baseProb = baseProb,
                keptByTopK = kept,
                samplingProb = if (kept) (baseProb / keptSum).toFloat() else 0f,
            )
        }
    }

    fun sampleNext(
        candidates: List<DecodingCandidate>,
        greedyMode: Boolean,
        random: Random = Random.Default,
    ): Pair<DecodingCandidate, Int>? {
        val kept = candidates.filter { it.keptByTopK }
        if (kept.isEmpty()) return null
        if (greedyMode || kept.size == 1) {
            return kept.first() to 1
        }
        val r = random.nextFloat()
        var acc = 0f
        kept.forEachIndexed { idx, cand ->
            acc += cand.samplingProb
            if (r <= acc || idx == kept.lastIndex) {
                return cand to (idx + 1)
            }
        }
        return kept.first() to 1
    }
}
