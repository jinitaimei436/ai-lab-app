package com.example.engine.learn

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

data class TerrainPoint(
    val w1: Float,
    val w2: Float,
    val loss: Float,
    val gradW1: Float,
    val gradW2: Float,
)

enum class DescentStatus(val label: String) {
    READY("待启动"),
    DESCENDING("稳步下降中"),
    CONVERGED("已收敛至谷底"),
    OSCILLATING("震荡/发散警告"),
}

data class MicroOverfitStep(
    val step: Int,
    val loss: Float,
    val generatedPreview: String,
)

/**
 * Mathematical engine for EXP-05:
 * 1) 2D Anisotropic Loss Landscape Gradient Descent with exact partial derivatives.
 * 2) Real 2-layer character neural network trained via exact analytical backpropagation
 *    on a short Chinese target sentence so users witness genuine loss drop & emergence in seconds.
 */
object GradientLabEngine {

    const val START_W1 = -1.45f
    const val START_W2 = 0.85f
    const val MIN_W1 = 0.15f
    const val MIN_W2 = -0.10f

    val lrPresets: List<Pair<String, Float>> = listOf(
        "过小 0.03" to 0.03f,
        "黄金 0.18" to 0.18f,
        "偏大 0.40" to 0.40f,
        "发散 0.54" to 0.54f,
    )

    val overfitTargets: List<Pair<String, String>> = listOf(
        "唐诗名句" to "床前明月光，疑是地上霜。",
        "实验室口号" to "梯度指方向，迭代出智能。",
        "武侠短句" to "白衣踏月来，一剑破寒风。",
    )

    /**
     * Anisotropic ravine loss surface L(w1, w2):
     * gentle slope along w1, steep curvature along w2 -> vividly illustrates LR overshoot!
     */
    fun lossAt(w1: Float, w2: Float): Float {
        val dx = w1 - MIN_W1
        val dy = w2 - MIN_W2
        return (0.45f * dx * dx + 2.4f * dy * dy + 0.08f * sin(2.2f * dx) + 0.10f)
            .coerceAtLeast(0.02f)
    }

    fun gradientAt(w1: Float, w2: Float): Pair<Float, Float> {
        val dx = w1 - MIN_W1
        val dy = w2 - MIN_W2
        val g1 = 0.90f * dx + 0.08f * 2.2f * cos(2.2f * dx)
        val g2 = 4.8f * dy
        return g1 to g2
    }

    fun createPoint(w1: Float, w2: Float): TerrainPoint {
        val (g1, g2) = gradientAt(w1, w2)
        return TerrainPoint(
            w1 = w1,
            w2 = w2,
            loss = lossAt(w1, w2),
            gradW1 = g1,
            gradW2 = g2,
        )
    }

    fun initialPoint(): TerrainPoint = createPoint(START_W1, START_W2)

    fun stepGradientDescent(
        current: TerrainPoint,
        learningRate: Float,
    ): Pair<TerrainPoint, DescentStatus> {
        val nextW1 = (current.w1 - learningRate * current.gradW1).coerceIn(-2.4f, 2.4f)
        val nextW2 = (current.w2 - learningRate * current.gradW2).coerceIn(-1.9f, 1.9f)
        val nextPt = createPoint(nextW1, nextW2)
        val distToMin = hypot(nextPt.w1 - MIN_W1, nextPt.w2 - MIN_W2)

        val status = when {
            abs(nextW1) >= 2.35f || abs(nextW2) >= 1.85f || nextPt.loss > current.loss * 1.15f + 0.1f ->
                DescentStatus.OSCILLATING
            distToMin < 0.09f -> DescentStatus.CONVERGED
            else -> DescentStatus.DESCENDING
        }
        return nextPt to status
    }

    /**
     * Runs a genuine 2-layer neural network (context-2 bigram embedding -> hidden tanh -> linear logits)
     * with exact analytical backpropagation and SGD on [targetPhrase], returning recorded training
     * snapshots so users watch real backpropagation turn gibberish into exact text.
     */
    fun runMicroOverfitDemo(
        targetPhrase: String,
        totalSteps: Int = 60,
    ): List<MicroOverfitStep> {
        val chars = targetPhrase.toList()
        if (chars.size < 4) return emptyList()

        val vocab = chars.distinct()
        val charToId = vocab.withIndex().associate { (i, c) -> c to i }
        val vSize = vocab.size
        val ids = chars.map { charToId.getValue(it) }

        val hiddenSize = 20
        val rng = Random(42)

        // Input: concatenation of (prev2 one-hot, prev1 one-hot) -> size = 2 * vSize
        val inSize = 2 * vSize
        val w1 = FloatArray(inSize * hiddenSize) { ((rng.nextFloat() - 0.5f) * 0.7f) }
        val b1 = FloatArray(hiddenSize)
        val w2 = FloatArray(hiddenSize * vSize) { ((rng.nextFloat() - 0.5f) * 0.7f) }
        val b2 = FloatArray(vSize)

        fun forwardProbs(prev2: Int, prev1: Int, hiddenOut: FloatArray): FloatArray {
            for (h in 0 until hiddenSize) {
                var sum = b1[h]
                if (prev2 >= 0) sum += w1[prev2 * hiddenSize + h]
                if (prev1 >= 0) sum += w1[(vSize + prev1) * hiddenSize + h]
                hiddenOut[h] = tanh(sum.toDouble()).toFloat()
            }
            val logits = FloatArray(vSize)
            var maxL = Float.NEGATIVE_INFINITY
            for (o in 0 until vSize) {
                var sum = b2[o]
                for (h in 0 until hiddenSize) {
                    sum += hiddenOut[h] * w2[h * vSize + o]
                }
                logits[o] = sum
                if (sum > maxL) maxL = sum
            }
            var sumExp = 0.0
            val probs = FloatArray(vSize)
            for (o in 0 until vSize) {
                val e = exp((logits[o] - maxL).toDouble())
                probs[o] = e.toFloat()
                sumExp += e
            }
            for (o in 0 until vSize) {
                probs[o] = (probs[o] / sumExp).toFloat()
            }
            return probs
        }

        fun greedyGenerate(): String {
            val sb = StringBuilder()
            sb.append(vocab[ids[0]])
            var p2 = -1
            var p1 = ids[0]
            val hBuf = FloatArray(hiddenSize)
            for (pos in 1 until ids.size) {
                val probs = forwardProbs(p2, p1, hBuf)
                var bestId = 0
                var bestP = probs[0]
                for (o in 1 until vSize) {
                    if (probs[o] > bestP) {
                        bestP = probs[o]
                        bestId = o
                    }
                }
                sb.append(vocab[bestId])
                p2 = p1
                p1 = bestId
            }
            return sb.toString()
        }

        val records = mutableListOf<MicroOverfitStep>()
        val hBuf = FloatArray(hiddenSize)
        val lr = 0.35f

        for (step in 0..totalSteps) {
            var totalLoss = 0.0
            val gw1 = FloatArray(w1.size)
            val gb1 = FloatArray(b1.size)
            val gw2 = FloatArray(w2.size)
            val gb2 = FloatArray(b2.size)

            val sampleCount = ids.size - 1
            for (pos in 1 until ids.size) {
                val prev2 = if (pos >= 2) ids[pos - 2] else -1
                val prev1 = ids[pos - 1]
                val target = ids[pos]

                val probs = forwardProbs(prev2, prev1, hBuf)
                val pTarget = probs[target].coerceIn(1e-7f, 1f)
                totalLoss += -ln(pTarget.toDouble())

                // dLoss / dLogits = probs - one_hot(target)
                val dLogits = FloatArray(vSize) { o ->
                    (probs[o] - if (o == target) 1f else 0f) / sampleCount
                }

                // Backprop through W2, b2 and accumulate dHidden
                val dHidden = FloatArray(hiddenSize)
                for (o in 0 until vSize) {
                    val dl = dLogits[o]
                    gb2[o] += dl
                    for (h in 0 until hiddenSize) {
                        gw2[h * vSize + o] += hBuf[h] * dl
                        dHidden[h] += w2[h * vSize + o] * dl
                    }
                }

                // Backprop through tanh and W1, b1
                for (h in 0 until hiddenSize) {
                    val dhPre = dHidden[h] * (1f - hBuf[h] * hBuf[h])
                    gb1[h] += dhPre
                    if (prev2 >= 0) gw1[prev2 * hiddenSize + h] += dhPre
                    if (prev1 >= 0) gw1[(vSize + prev1) * hiddenSize + h] += dhPre
                }
            }

            val avgLoss = (totalLoss / sampleCount).toFloat()
            if (step == 0 || step % 2 == 0 || step == totalSteps) {
                records.add(
                    MicroOverfitStep(
                        step = step,
                        loss = avgLoss,
                        generatedPreview = greedyGenerate(),
                    ),
                )
            }

            // SGD parameter update
            for (i in w1.indices) w1[i] -= lr * gw1[i]
            for (i in b1.indices) b1[i] -= lr * gb1[i]
            for (i in w2.indices) w2[i] -= lr * gw2[i]
            for (i in b2.indices) b2[i] -= lr * gb2[i]
        }

        return records
    }
}
