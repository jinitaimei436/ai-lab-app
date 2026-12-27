package com.example.engine.gpt

import com.example.data.local.CorpusEntity
import com.example.data.model.CorpusMixStrategy
import com.example.data.repository.AILabRepository
import kotlin.random.Random

data class MixedCorpusShard(
    val corpusId: String,
    val title: String,
    val normalizedWeight: Float,
    val trainTokens: IntArray,
    val valTokens: IntArray,
)

/**
 * Memory-efficient modular multi-corpus dataset supporting Weighted Sampling,
 * Interleaved Paragraph Shuffle, and Sequential Concatenation across multiple
 * built-in or user-imported training corpus files (up to millions of tokens in IntArrays).
 */
class ModularCorpusDataset(
    val tokenizer: MicroTokenizer,
    val strategy: CorpusMixStrategy,
    val shards: List<MixedCorpusShard>,
    val mixSummary: String,
    private val mergedTrainTokens: IntArray?,
    private val mergedValTokens: IntArray?,
) {
    val totalTrainTokens: Long = mergedTrainTokens?.size?.toLong()
        ?: shards.sumOf { it.trainTokens.size.toLong() }
    val totalValTokens: Long = mergedValTokens?.size?.toLong()
        ?: shards.sumOf { it.valTokens.size.toLong() }
    val totalTokens: Long = totalTrainTokens + totalValTokens

    private val cumulativeWeights: FloatArray = FloatArray(shards.size).also { cdf ->
        var acc = 0f
        shards.forEachIndexed { idx, shard ->
            acc += shard.normalizedWeight
            cdf[idx] = acc
        }
        if (cdf.isNotEmpty()) cdf[cdf.lastIndex] = 1f
    }

    /**
     * Fills [inputOut] and [targetOut] with a [seqLen]-token training window sampled
     * according to the active mixing strategy. Returns actual valid sequence length.
     */
    fun sampleTrainWindow(
        seqLen: Int,
        inputOut: IntArray,
        targetOut: IntArray,
        rng: Random,
    ): Int {
        val source = mergedTrainTokens ?: pickShard(rng).trainTokens
        return sliceRandomWindow(source, seqLen, inputOut, targetOut, rng)
    }

    fun sampleValWindow(
        seqLen: Int,
        inputOut: IntArray,
        targetOut: IntArray,
        rng: Random,
    ): Int {
        val source = mergedValTokens ?: pickShard(rng).valTokens
        return sliceRandomWindow(source, seqLen, inputOut, targetOut, rng)
    }

    fun samplePromptSeed(maxChars: Int = 5, rng: Random = Random.Default): String {
        val source = mergedTrainTokens ?: shards.firstOrNull()?.trainTokens ?: return "明月"
        if (source.size <= maxChars + 2) {
            return tokenizer.decodeIds(source, 0, source.size.coerceAtMost(maxChars))
        }
        // Prefer starting right after a newline or punctuation for cleaner readable snapshots
        val startRange = (source.size - maxChars - 2).coerceAtLeast(1)
        var start = rng.nextInt(startRange)
        val newlineId = tokenizer.encodeString("\n").firstOrNull() ?: -1
        for (offset in 0 until 40) {
            val idx = (start + offset) % startRange
            if (source[idx] == newlineId && idx + 1 + maxChars < source.size) {
                start = idx + 1
                break
            }
        }
        return tokenizer.decodeIds(source, start, maxChars).trim().ifEmpty { "明月" }
    }

    private fun pickShard(rng: Random): MixedCorpusShard {
        if (shards.size == 1) return shards[0]
        val r = rng.nextFloat()
        for (i in cumulativeWeights.indices) {
            if (r <= cumulativeWeights[i]) return shards[i]
        }
        return shards.last()
    }

    private fun sliceRandomWindow(
        source: IntArray,
        seqLen: Int,
        inputOut: IntArray,
        targetOut: IntArray,
        rng: Random,
    ): Int {
        if (source.size < 2) {
            inputOut[0] = MicroTokenizer.BOS_ID
            targetOut[0] = MicroTokenizer.EOS_ID
            return 1
        }
        val actualLen = seqLen.coerceAtMost(source.size - 1)
        val maxStart = (source.size - actualLen - 1).coerceAtLeast(1)
        val start = rng.nextInt(maxStart)
        for (i in 0 until actualLen) {
            inputOut[i] = source[start + i]
            targetOut[i] = source[start + i + 1]
        }
        return actualLen
    }

    companion object {
        private const val MAX_INTERLEAVE_TOKENS = 4_000_000

        /**
         * Builds a modular mixed dataset from selected [corporaWithWeights] using [repository]
         * streaming readers so multi-million-char corpora fit smoothly in RAM as compact IntArrays.
         */
        fun build(
            corporaWithWeights: List<Pair<CorpusEntity, Float>>,
            strategy: CorpusMixStrategy,
            repository: AILabRepository,
            existingTokenizer: MicroTokenizer? = null,
            maxVocabSize: Int = MicroTokenizer.DEFAULT_MAX_VOCAB,
        ): ModularCorpusDataset {
            require(corporaWithWeights.isNotEmpty()) { "至少需要选择 1 个语料模块" }

            val rawWeightSum = corporaWithWeights.sumOf { it.second.toDouble().coerceAtLeast(0.05) }
                .coerceAtLeast(0.05)
            val normalizedItems = corporaWithWeights.map { (corpus, w) ->
                corpus to (w.coerceAtLeast(0.05f) / rawWeightSum.toFloat())
            }

            val tokenizer = existingTokenizer ?: MicroTokenizer.buildFromLineProviders(
                lineProviders = normalizedItems.map { (corpus, _) ->
                    { consumer: (String) -> Unit -> repository.streamCorpusLines(corpus, consumer) }
                },
                maxVocabSize = maxVocabSize,
            )

            val shards = normalizedItems.map { (corpus, normWeight) ->
                val allTokens = encodeCorpusStreaming(corpus, tokenizer, repository)
                val (trainArr, valArr) = splitTrainVal(allTokens)
                MixedCorpusShard(
                    corpusId = corpus.id,
                    title = corpus.title,
                    normalizedWeight = normWeight,
                    trainTokens = trainArr,
                    valTokens = valArr,
                )
            }

            val mixSummary = normalizedItems.joinToString(" + ") { (c, w) ->
                "${c.title} ${(w * 100f).toInt()}%"
            }

            return when (strategy) {
                CorpusMixStrategy.WEIGHTED_SAMPLING -> {
                    ModularCorpusDataset(
                        tokenizer = tokenizer,
                        strategy = strategy,
                        shards = shards,
                        mixSummary = mixSummary,
                        mergedTrainTokens = null,
                        mergedValTokens = null,
                    )
                }
                CorpusMixStrategy.CONCATENATE -> {
                    val mergedTrain = concatIntArrays(shards.map { it.trainTokens })
                    val mergedVal = concatIntArrays(shards.map { it.valTokens })
                    ModularCorpusDataset(
                        tokenizer = tokenizer,
                        strategy = strategy,
                        shards = shards,
                        mixSummary = mixSummary,
                        mergedTrainTokens = mergedTrain,
                        mergedValTokens = mergedVal,
                    )
                }
                CorpusMixStrategy.INTERLEAVED_SHUFFLE -> {
                    val rng = Random(2026)
                    val mergedTrain = interleaveShards(shards.map { it.trainTokens to it.normalizedWeight }, rng)
                    val mergedVal = interleaveShards(shards.map { it.valTokens to it.normalizedWeight }, rng)
                    ModularCorpusDataset(
                        tokenizer = tokenizer,
                        strategy = strategy,
                        shards = shards,
                        mixSummary = mixSummary,
                        mergedTrainTokens = mergedTrain,
                        mergedValTokens = mergedVal,
                    )
                }
            }
        }

        fun buildFromAssembly(
            assembly: com.example.engine.corpus.CorpusAssemblyResult,
            strategy: CorpusMixStrategy,
            existingTokenizer: MicroTokenizer? = null,
            maxVocabSize: Int = MicroTokenizer.DEFAULT_MAX_VOCAB,
        ): ModularCorpusDataset {
            require(assembly.trainText.isNotEmpty()) { "预处理后没有可用训练语料，请检查清洗规则或最小字数设置" }

            val tokenizer = existingTokenizer ?: MicroTokenizer.buildFromLineProviders(
                lineProviders = listOf(
                    { consumer -> assembly.trainText.lineSequence().forEach(consumer) },
                    { consumer -> assembly.valText.lineSequence().forEach(consumer) },
                ),
                maxVocabSize = maxVocabSize,
            )

            val trainTokens = tokenizer.encodeString(assembly.trainText)
            val valTokens = if (assembly.valText.length >= 32) {
                tokenizer.encodeString(assembly.valText)
            } else {
                val splitIdx = (trainTokens.size * 0.90).toInt().coerceIn(1, trainTokens.size)
                if (trainTokens.size - splitIdx >= 16) {
                    trainTokens.copyOfRange(splitIdx, trainTokens.size)
                } else {
                    trainTokens
                }
            }

            val singleShard = MixedCorpusShard(
                corpusId = "assembled_pipeline",
                title = "预处理拼装语料",
                normalizedWeight = 1f,
                trainTokens = trainTokens,
                valTokens = valTokens,
            )

            return ModularCorpusDataset(
                tokenizer = tokenizer,
                strategy = strategy,
                shards = listOf(singleShard),
                mixSummary = assembly.mixSummary.ifBlank { "预处理混合语料" },
                mergedTrainTokens = trainTokens,
                mergedValTokens = valTokens,
            )
        }

        private fun encodeCorpusStreaming(
            corpus: CorpusEntity,
            tokenizer: MicroTokenizer,
            repository: AILabRepository,
        ): IntArray {
            val estimated = corpus.charCount.coerceAtLeast(64)
            var buf = IntArray(estimated + 128)
            var size = 0

            fun appendId(id: Int) {
                if (size >= buf.size) {
                    buf = buf.copyOf((buf.size * 3) / 2 + 256)
                }
                buf[size++] = id
            }

            val newlineId = tokenizer.encodeString("\n").firstOrNull() ?: MicroTokenizer.UNK_ID
            repository.streamCorpusLines(corpus) { line ->
                val encoded = tokenizer.encodeString(line)
                for (id in encoded) appendId(id)
                appendId(newlineId)
            }
            return if (size == buf.size) buf else buf.copyOf(size)
        }

        private fun splitTrainVal(tokens: IntArray): Pair<IntArray, IntArray> {
            if (tokens.size < 120) {
                return tokens to tokens
            }
            val splitIdx = (tokens.size * 0.90).toInt().coerceIn(64, tokens.size - 48)
            return tokens.copyOfRange(0, splitIdx) to tokens.copyOfRange(splitIdx, tokens.size)
        }

        private fun concatIntArrays(arrays: List<IntArray>): IntArray {
            val total = arrays.sumOf { it.size }
            val out = IntArray(total)
            var offset = 0
            for (a in arrays) {
                a.copyInto(out, offset)
                offset += a.size
            }
            return out
        }

        private fun interleaveShards(
            weightedArrays: List<Pair<IntArray, Float>>,
            rng: Random,
        ): IntArray {
            if (weightedArrays.size == 1) return weightedArrays[0].first
            val blockSize = 128
            val blocks = ArrayList<IntArray>()
            var totalLen = 0

            // Slice each shard into contiguous 128-token narrative blocks, then shuffle blocks
            for ((arr, weight) in weightedArrays) {
                val repeatFactor = (weight * weightedArrays.size).coerceIn(0.4f, 3.0f)
                val targetBlocks = ((arr.size / blockSize).coerceAtLeast(1) * repeatFactor).toInt().coerceAtLeast(1)
                val maxStart = (arr.size - blockSize).coerceAtLeast(1)
                for (b in 0 until targetBlocks) {
                    if (totalLen >= MAX_INTERLEAVE_TOKENS) break
                    val start = if (arr.size <= blockSize) 0 else (b * blockSize) % maxStart
                    val end = (start + blockSize).coerceAtMost(arr.size)
                    val slice = arr.copyOfRange(start, end)
                    blocks.add(slice)
                    totalLen += slice.size
                }
            }
            blocks.shuffle(rng)
            return concatIntArrays(blocks)
        }
    }
}
