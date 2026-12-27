package com.example.engine.learn

data class TokenChipItem(
    val id: Int,
    val text: String,
    val colorIndex: Int,
    val isMerged: Boolean,
)

data class BpeMergeRule(
    val step: Int,
    val left: String,
    val right: String,
    val merged: String,
    val newTokenId: Int,
    val frequency: Int,
)

data class TokenizationLabResult(
    val rawText: String,
    val originalCharCount: Int,
    val tokens: List<TokenChipItem>,
    val vocabEntries: List<Pair<Int, String>>,
    val mergeHistory: List<BpeMergeRule>,
    val nextCandidatePair: Triple<String, String, Int>?,
    val compressionRatio: Float,
)

/**
 * Real Character-level & iterative Byte-Pair Encoding (BPE) educational engine for EXP-01.
 */
object TokenizationLabEngine {

    val sampleSentences: List<Pair<String, String>> = listOf(
        "AI 原理" to "人工智能实验室正在训练大语言模型，人工智能让大语言模型更直观！",
        "唐诗韵律" to "床前明月光，疑是地上霜。举头望明月，低头思明月。",
        "中英混合" to "Transformer架构让LLM理解上下文，LLM的核心是Transformer。",
        "高频短语" to "深度学习需要数据，深度学习需要算力，深度学习改变世界。",
    )

    fun analyze(
        rawText: String,
        appliedMerges: List<Pair<String, String>>,
    ): TokenizationLabResult {
        val cleaned = rawText.ifEmpty { "人工智能" }
        val baseChars = cleaned.map { it.toString() }

        // Assign deterministic base vocabulary IDs in order of appearance
        val vocabToId = LinkedHashMap<String, Int>()
        for (ch in baseChars) {
            if (!vocabToId.containsKey(ch)) {
                vocabToId[ch] = vocabToId.size + 100
            }
        }
        val baseVocabLimit = vocabToId.size + 100

        var sequence = baseChars.toList()
        val history = mutableListOf<BpeMergeRule>()

        appliedMerges.forEachIndexed { idx, (left, right) ->
            val count = countPair(sequence, left, right)
            if (count > 0) {
                val merged = left + right
                val newId = vocabToId.getOrPut(merged) { 100 + vocabToId.size }
                sequence = mergePair(sequence, left, right, merged)
                history.add(
                    BpeMergeRule(
                        step = idx + 1,
                        left = left,
                        right = right,
                        merged = merged,
                        newTokenId = newId,
                        frequency = count,
                    ),
                )
            }
        }

        val nextCandidate = findMostFrequentPair(sequence)

        val tokenItems = sequence.map { tok ->
            val id = vocabToId[tok] ?: 0
            TokenChipItem(
                id = id,
                text = tok,
                colorIndex = (id - 100).coerceAtLeast(0),
                isMerged = id >= baseVocabLimit,
            )
        }

        val vocabList = vocabToId.entries.map { it.value to it.key }
        val ratio = if (sequence.isEmpty()) 1f else baseChars.size.toFloat() / sequence.size.toFloat()

        return TokenizationLabResult(
            rawText = cleaned,
            originalCharCount = baseChars.size,
            tokens = tokenItems,
            vocabEntries = vocabList,
            mergeHistory = history,
            nextCandidatePair = nextCandidate,
            compressionRatio = ratio,
        )
    }

    fun findNextBestPair(
        rawText: String,
        currentMerges: List<Pair<String, String>>,
    ): Pair<String, String>? {
        val result = analyze(rawText, currentMerges)
        val cand = result.nextCandidatePair ?: return null
        return if (cand.third >= 2) cand.first to cand.second else null
    }

    private fun countPair(seq: List<String>, left: String, right: String): Int {
        var count = 0
        var i = 0
        while (i < seq.size - 1) {
            if (seq[i] == left && seq[i + 1] == right) {
                count++
                i += 2
            } else {
                i++
            }
        }
        return count
    }

    private fun mergePair(
        seq: List<String>,
        left: String,
        right: String,
        merged: String,
    ): List<String> {
        val out = ArrayList<String>(seq.size)
        var i = 0
        while (i < seq.size) {
            if (i < seq.size - 1 && seq[i] == left && seq[i + 1] == right) {
                out.add(merged)
                i += 2
            } else {
                out.add(seq[i])
                i++
            }
        }
        return out
    }

    private fun findMostFrequentPair(seq: List<String>): Triple<String, String, Int>? {
        if (seq.size < 2) return null
        val counts = LinkedHashMap<Pair<String, String>, Int>()
        for (i in 0 until seq.size - 1) {
            val pair = seq[i] to seq[i + 1]
            // Skip merging punctuation with letters to keep pedagogical clarity clean
            if (pair.first.isBlank() || pair.second.isBlank()) continue
            counts[pair] = (counts[pair] ?: 0) + 1
        }
        val best = counts.maxByOrNull { it.value } ?: return null
        return Triple(best.key.first, best.key.second, best.value)
    }
}
