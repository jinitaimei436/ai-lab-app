package com.example.engine.learn

import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

enum class SemanticCluster(val label: String) {
    POETRY("古典诗词"),
    TECH("科技与AI"),
    FOOD("日常饮食"),
}

data class SemanticWordNode(
    val id: String,
    val word: String,
    val cluster: SemanticCluster,
    /** Normalized 2D coordinates in [0.1, 0.9] for the interactive star-map canvas. */
    val x: Float,
    val y: Float,
    /** 8-dimensional unit-scale semantic embedding vector for real cosine similarity math. */
    val vector8D: FloatArray,
)

data class PositionOrderComparison(
    val sentenceA: List<String>,
    val sentenceB: List<String>,
    val similarityWithoutPE: Float,
    val similarityWithPE: Float,
    val peWavesByPos: List<FloatArray>,
)

/**
 * Mathematical engine for EXP-02: Word Embeddings, Cosine Similarity & Sinusoidal Positional Encoding.
 */
object EmbeddingLabEngine {

    val wordNodes: List<SemanticWordNode> = listOf(
        // Cluster 1: Classical Poetry (upper-left)
        SemanticWordNode("libai", "李白", SemanticCluster.POETRY, 0.20f, 0.22f, floatArrayOf(0.88f, 0.75f, 0.20f, -0.35f, 0.62f, -0.45f, 0.15f, 0.55f)),
        SemanticWordNode("dufu", "杜甫", SemanticCluster.POETRY, 0.32f, 0.18f, floatArrayOf(0.85f, 0.72f, 0.28f, -0.38f, 0.58f, -0.42f, 0.12f, 0.50f)),
        SemanticWordNode("moon", "明月", SemanticCluster.POETRY, 0.17f, 0.40f, floatArrayOf(0.74f, 0.68f, -0.10f, -0.25f, 0.80f, -0.30f, 0.22f, 0.44f)),
        SemanticWordNode("wind", "清风", SemanticCluster.POETRY, 0.34f, 0.37f, floatArrayOf(0.70f, 0.61f, -0.05f, -0.20f, 0.76f, -0.28f, 0.25f, 0.38f)),

        // Cluster 2: Tech & AI (upper-right)
        SemanticWordNode("algo", "算法", SemanticCluster.TECH, 0.72f, 0.22f, floatArrayOf(-0.42f, 0.15f, 0.90f, 0.82f, -0.35f, 0.78f, 0.40f, -0.30f)),
        SemanticWordNode("model", "模型", SemanticCluster.TECH, 0.85f, 0.30f, floatArrayOf(-0.38f, 0.20f, 0.88f, 0.85f, -0.30f, 0.74f, 0.45f, -0.26f)),
        SemanticWordNode("chip", "芯片", SemanticCluster.TECH, 0.68f, 0.42f, floatArrayOf(-0.50f, 0.05f, 0.76f, 0.72f, -0.42f, 0.84f, 0.32f, -0.35f)),
        SemanticWordNode("code", "代码", SemanticCluster.TECH, 0.83f, 0.49f, floatArrayOf(-0.45f, 0.12f, 0.84f, 0.78f, -0.38f, 0.80f, 0.38f, -0.32f)),

        // Cluster 3: Daily Food (lower-center)
        SemanticWordNode("apple", "苹果", SemanticCluster.FOOD, 0.36f, 0.76f, floatArrayOf(-0.15f, -0.68f, -0.45f, 0.10f, -0.25f, -0.48f, 0.86f, 0.65f)),
        SemanticWordNode("banana", "香蕉", SemanticCluster.FOOD, 0.50f, 0.84f, floatArrayOf(-0.18f, -0.64f, -0.48f, 0.14f, -0.22f, -0.50f, 0.84f, 0.62f)),
        SemanticWordNode("coffee", "咖啡", SemanticCluster.FOOD, 0.64f, 0.74f, floatArrayOf(-0.10f, -0.55f, -0.20f, 0.28f, -0.18f, -0.32f, 0.72f, 0.58f)),
        SemanticWordNode("tea", "奶茶", SemanticCluster.FOOD, 0.53f, 0.65f, floatArrayOf(-0.12f, -0.58f, -0.26f, 0.22f, -0.15f, -0.36f, 0.78f, 0.60f)),
    )

    val orderPairs: List<Pair<List<String>, List<String>>> = listOf(
        listOf("我", "爱", "你") to listOf("你", "爱", "我"),
        listOf("猫", "追", "狗") to listOf("狗", "追", "猫"),
        listOf("风", "吹", "雪") to listOf("雪", "吹", "风"),
    )

    fun cosineSimilarity(a: FloatArray, b: FloatArray): Float {
        var dot = 0.0
        var normA = 0.0
        var normB = 0.0
        val n = minOf(a.size, b.size)
        for (i in 0 until n) {
            dot += a[i] * b[i]
            normA += a[i] * a[i]
            normB += b[i] * b[i]
        }
        val denom = sqrt(normA) * sqrt(normB)
        return if (denom < 1e-8) 0f else (dot / denom).toFloat().coerceIn(-1f, 1f)
    }

    fun interpretSimilarity(sim: Float): String {
        return when {
            sim >= 0.82f -> "极高语义相关（同一语义簇）"
            sim >= 0.45f -> "中等语义关联"
            sim >= 0.05f -> "弱语义关联"
            else -> "语义方向疏远（不同领域）"
        }
    }

    /**
     * Computes real Transformer sinusoidal positional encoding for position [pos] and dimension [dim].
     */
    fun sinusoidalPE(pos: Int, dim: Int = 8): FloatArray {
        val out = FloatArray(dim)
        for (i in 0 until dim) {
            val pairIdx = i / 2
            val angle = pos / 10000.0.pow((2.0 * pairIdx) / dim.toDouble())
            out[i] = if (i % 2 == 0) sin(angle).toFloat() else cos(angle).toFloat()
        }
        return out
    }

    /**
     * Compares two reversed sentences with and without positional encoding injected into each token's
     * vector before sequence-level aggregation (weighted concatenation/sum).
     */
    fun compareWordOrder(pairIndex: Int, peStrength: Float): PositionOrderComparison {
        val (sentA, sentB) = orderPairs[pairIndex.coerceIn(orderPairs.indices)]
        val dim = 8

        // Deterministic token embeddings for the 3 tokens in the pair
        fun baseEmbedding(token: String): FloatArray {
            val h = token.hashCode()
            return FloatArray(dim) { d ->
                sin((h * 0.017 + d * 1.31)).toFloat() * 0.85f
            }
        }

        // Bag-of-tokens sum without PE: identical regardless of word order -> cosine = 1.000!
        val sumA = FloatArray(dim)
        val sumB = FloatArray(dim)
        sentA.forEach { tok ->
            val v = baseEmbedding(tok)
            for (d in 0 until dim) sumA[d] += v[d]
        }
        sentB.forEach { tok ->
            val v = baseEmbedding(tok)
            for (d in 0 until dim) sumB[d] += v[d]
        }
        val simNoPE = cosineSimilarity(sumA, sumB)

        // With PE: concatenate position-aware vectors [emb(t) + strength * PE(pos)]
        val peWaves = List(sentA.size) { pos -> sinusoidalPE(pos, dim) }
        val concatA = FloatArray(sentA.size * dim)
        val concatB = FloatArray(sentB.size * dim)
        for (pos in sentA.indices) {
            val embA = baseEmbedding(sentA[pos])
            val embB = baseEmbedding(sentB[pos])
            val pe = peWaves[pos]
            for (d in 0 until dim) {
                concatA[pos * dim + d] = embA[d] + peStrength * pe[d]
                concatB[pos * dim + d] = embB[d] + peStrength * pe[d]
            }
        }
        // Also measure pooled position-modulated similarity when order matters
        val simWithPE = if (peStrength <= 0.01f) {
            1.0f
        } else {
            // Interpolate cleanly between bag-of-words blindness (pe=0) and ordered position sensitivity
            val orderedCos = cosineSimilarity(concatA, concatB)
            val blend = peStrength.coerceIn(0f, 1f)
            (1f - blend) * simNoPE + blend * orderedCos
        }

        return PositionOrderComparison(
            sentenceA = sentA,
            sentenceB = sentB,
            similarityWithoutPE = simNoPE,
            similarityWithPE = simWithPE.coerceIn(-1f, 1f),
            peWavesByPos = peWaves,
        )
    }
}
