package com.example.engine.learn

import kotlin.math.exp
import kotlin.math.ln

data class CandidateTokenLogit(
    val token: String,
    val logit: Float,
    val isTarget: Boolean,
)

data class NextTokenScenario(
    val id: String,
    val label: String,
    val prompt: String,
    val targetToken: String,
    val candidates: List<CandidateTokenLogit>,
)

data class ScoredCandidate(
    val token: String,
    val logit: Float,
    val probability: Float,
    val isTarget: Boolean,
)

data class SoftmaxAnalysis(
    val temperature: Float,
    val candidates: List<ScoredCandidate>,
    val targetProbability: Float,
    val crossEntropyLoss: Float,
    val perplexity: Float,
    val entropy: Float,
)

/**
 * Mathematical engine for EXP-04: Temperature-scaled Softmax, Shannon Entropy,
 * Cross-Entropy Loss (-ln p), and Perplexity (exp(Loss)).
 */
object LossLabEngine {

    val scenarios: List<NextTokenScenario> = listOf(
        NextTokenScenario(
            id = "poem_moon",
            label = "唐诗接龙",
            prompt = "床前明月",
            targetToken = "光",
            candidates = listOf(
                CandidateTokenLogit("光", 4.2f, true),
                CandidateTokenLogit("照", 2.9f, false),
                CandidateTokenLogit("夜", 2.1f, false),
                CandidateTokenLogit("影", 1.7f, false),
                CandidateTokenLogit("色", 1.1f, false),
                CandidateTokenLogit("人", 0.2f, false),
            ),
        ),
        NextTokenScenario(
            id = "spring_dawn",
            label = "春晓韵律",
            prompt = "春眠不觉",
            targetToken = "晓",
            candidates = listOf(
                CandidateTokenLogit("晓", 3.9f, true),
                CandidateTokenLogit("冷", 2.3f, false),
                CandidateTokenLogit("晚", 2.0f, false),
                CandidateTokenLogit("梦", 1.5f, false),
                CandidateTokenLogit("春", 0.9f, false),
                CandidateTokenLogit("风", 0.3f, false),
            ),
        ),
        NextTokenScenario(
            id = "ai_future",
            label = "科技句式",
            prompt = "大语言模型正在改变",
            targetToken = "世",
            candidates = listOf(
                CandidateTokenLogit("世", 3.6f, true),
                CandidateTokenLogit("我", 3.1f, false),
                CandidateTokenLogit("未", 2.6f, false),
                CandidateTokenLogit("科", 1.8f, false),
                CandidateTokenLogit("人", 1.4f, false),
                CandidateTokenLogit("雨", -0.4f, false),
            ),
        ),
    )

    fun evaluateSoftmax(
        scenario: NextTokenScenario,
        temperature: Float,
    ): SoftmaxAnalysis {
        val t = temperature.coerceIn(0.15f, 2.5f)
        val scaled = scenario.candidates.map { it.logit / t }
        val maxVal = scaled.maxOrNull() ?: 0f
        val exps = scaled.map { exp((it - maxVal).toDouble()) }
        val sumExp = exps.sum().coerceAtLeast(1e-12)

        val scored = scenario.candidates.mapIndexed { idx, c ->
            ScoredCandidate(
                token = c.token,
                logit = c.logit,
                probability = (exps[idx] / sumExp).toFloat(),
                isTarget = c.isTarget,
            )
        }.sortedByDescending { it.probability }

        val targetProb = scored.firstOrNull { it.isTarget }?.probability?.coerceIn(1e-6f, 1f) ?: 1e-6f
        val loss = (-ln(targetProb.toDouble())).toFloat()
        val ppl = exp(loss.toDouble()).toFloat()

        var entropy = 0.0
        for (item in scored) {
            val p = item.probability.toDouble()
            if (p > 1e-9) {
                entropy -= p * ln(p)
            }
        }

        return SoftmaxAnalysis(
            temperature = t,
            candidates = scored,
            targetProbability = targetProb,
            crossEntropyLoss = loss,
            perplexity = ppl,
            entropy = entropy.toFloat(),
        )
    }

    fun crossEntropyOf(probability: Float): Float {
        val p = probability.coerceIn(0.01f, 0.999f)
        return (-ln(p.toDouble())).toFloat()
    }

    fun interpretTemperature(t: Float): String {
        return when {
            t <= 0.45f -> "极低温（保守确定）：最高分候选独占几乎全部概率，输出稳重但缺乏变化。"
            t <= 1.15f -> "适中温度（均衡分布）：保留语义合理的主流候选，同时允许自然多样性。"
            else -> "高温（随机发散）：各候选概率趋于拉平，低分冷门字也更容易被抽中。"
        }
    }
}
