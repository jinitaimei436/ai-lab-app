package com.example.ui.learn

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.LabCurriculum
import com.example.data.repository.AILabRepository
import com.example.engine.learn.AttentionComputationResult
import com.example.engine.learn.AttentionHeadRole
import com.example.engine.learn.AttentionLabEngine
import com.example.engine.learn.AttentionPresetSentence
import com.example.engine.learn.DecodingCandidate
import com.example.engine.learn.DecodingLabEngine
import com.example.engine.learn.DecodingPromptPreset
import com.example.engine.learn.DescentStatus
import com.example.engine.learn.EmbeddingLabEngine
import com.example.engine.learn.GeneratedTokenTrace
import com.example.engine.learn.GradientLabEngine
import com.example.engine.learn.LossLabEngine
import com.example.engine.learn.MicroOverfitStep
import com.example.engine.learn.NextTokenScenario
import com.example.engine.learn.PositionOrderComparison
import com.example.engine.learn.SemanticWordNode
import com.example.engine.learn.SoftmaxAnalysis
import com.example.engine.learn.TerrainPoint
import com.example.engine.learn.TokenizationLabEngine
import com.example.engine.learn.TokenizationLabResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class Exp01UiState(
    val inputText: String = TokenizationLabEngine.sampleSentences.first().second,
    val merges: List<Pair<String, String>> = emptyList(),
    val result: TokenizationLabResult = TokenizationLabEngine.analyze(
        TokenizationLabEngine.sampleSentences.first().second,
        emptyList(),
    ),
)

data class Exp02UiState(
    val wordAId: String = "libai",
    val wordBId: String = "dufu",
    val activeSlotIsB: Boolean = true,
    val orderPairIndex: Int = 0,
    val peEnabled: Boolean = false,
    val peStrength: Float = 0f,
) {
    val wordA: SemanticWordNode
        get() = EmbeddingLabEngine.wordNodes.firstOrNull { it.id == wordAId }
            ?: EmbeddingLabEngine.wordNodes[0]

    val wordB: SemanticWordNode
        get() = EmbeddingLabEngine.wordNodes.firstOrNull { it.id == wordBId }
            ?: EmbeddingLabEngine.wordNodes[1]

    val cosineSimilarity: Float
        get() = EmbeddingLabEngine.cosineSimilarity(wordA.vector8D, wordB.vector8D)

    val orderComparison: PositionOrderComparison
        get() = EmbeddingLabEngine.compareWordOrder(
            pairIndex = orderPairIndex,
            peStrength = if (peEnabled) peStrength.coerceAtLeast(0.15f) else 0f,
        )
}

data class Exp03UiState(
    val presetIndex: Int = 0,
    val selectedQueryIndex: Int = AttentionLabEngine.presets.first().defaultQueryIndex,
    val selectedHead: AttentionHeadRole = AttentionHeadRole.SEMANTIC,
    val causalMaskEnabled: Boolean = true,
    val computation: AttentionComputationResult = AttentionLabEngine.computeAttention(
        preset = AttentionLabEngine.presets.first(),
        head = AttentionHeadRole.SEMANTIC,
        causalMask = true,
    ),
) {
    val preset: AttentionPresetSentence
        get() = AttentionLabEngine.presets[presetIndex.coerceIn(AttentionLabEngine.presets.indices)]
}

data class Exp04UiState(
    val scenarioIndex: Int = 0,
    val temperature: Float = 1.0f,
    val probeProbability: Float = 0.25f,
    val analysis: SoftmaxAnalysis = LossLabEngine.evaluateSoftmax(
        scenario = LossLabEngine.scenarios.first(),
        temperature = 1.0f,
    ),
) {
    val scenario: NextTokenScenario
        get() = LossLabEngine.scenarios[scenarioIndex.coerceIn(LossLabEngine.scenarios.indices)]

    val probeLoss: Float
        get() = LossLabEngine.crossEntropyOf(probeProbability)
}

data class Exp05UiState(
    val learningRate: Float = 0.18f,
    val trajectory: List<TerrainPoint> = listOf(GradientLabEngine.initialPoint()),
    val status: DescentStatus = DescentStatus.READY,
    val isAutoDescending: Boolean = false,
    val overfitPhraseIndex: Int = 0,
    val overfitRecords: List<MicroOverfitStep> = emptyList(),
    val visibleOverfitCount: Int = 0,
    val isRunningOverfit: Boolean = false,
) {
    val currentPoint: TerrainPoint
        get() = trajectory.lastOrNull() ?: GradientLabEngine.initialPoint()

    val overfitTargetText: String
        get() = GradientLabEngine.overfitTargets[overfitPhraseIndex.coerceIn(GradientLabEngine.overfitTargets.indices)].second

    val visibleOverfitSteps: List<MicroOverfitStep>
        get() = overfitRecords.take(visibleOverfitCount)
}

data class Exp06UiState(
    val presetIndex: Int = 0,
    val tokens: List<String> = DecodingLabEngine.presets.first().initialTokens,
    val contextWindowSize: Int = 6,
    val temperature: Float = 0.9f,
    val topK: Int = 3,
    val greedyMode: Boolean = false,
    val candidates: List<DecodingCandidate> = DecodingLabEngine.computeCandidates(
        presetId = DecodingLabEngine.presets.first().id,
        currentTokens = DecodingLabEngine.presets.first().initialTokens,
        temperature = 0.9f,
        topK = 3,
        greedyMode = false,
    ),
    val traces: List<GeneratedTokenTrace> = emptyList(),
    val isAutoGenerating: Boolean = false,
) {
    val preset: DecodingPromptPreset
        get() = DecodingLabEngine.presets[presetIndex.coerceIn(DecodingLabEngine.presets.indices)]

    val promptLength: Int
        get() = preset.initialTokens.size

    val activeWindowStart: Int
        get() = (tokens.size - contextWindowSize).coerceAtLeast(0)
}

class LearnExperimentViewModel(
    private val repository: AILabRepository,
) : ViewModel() {

    private val _exp01State = MutableStateFlow(Exp01UiState())
    val exp01State: StateFlow<Exp01UiState> = _exp01State.asStateFlow()

    private val _exp02State = MutableStateFlow(Exp02UiState())
    val exp02State: StateFlow<Exp02UiState> = _exp02State.asStateFlow()

    private val _exp03State = MutableStateFlow(Exp03UiState())
    val exp03State: StateFlow<Exp03UiState> = _exp03State.asStateFlow()

    private val _exp04State = MutableStateFlow(Exp04UiState())
    val exp04State: StateFlow<Exp04UiState> = _exp04State.asStateFlow()

    private val _exp05State = MutableStateFlow(Exp05UiState())
    val exp05State: StateFlow<Exp05UiState> = _exp05State.asStateFlow()

    private val _exp06State = MutableStateFlow(Exp06UiState())
    val exp06State: StateFlow<Exp06UiState> = _exp06State.asStateFlow()

    private var autoDescentJob: Job? = null
    private var overfitJob: Job? = null
    private var autoDecodeJob: Job? = null

    // --- EXP-01 Tokenization & BPE Actions ---

    fun updateExp01Text(newText: String) {
        val clipped = newText.take(120)
        _exp01State.value = Exp01UiState(
            inputText = clipped,
            merges = emptyList(),
            result = TokenizationLabEngine.analyze(clipped, emptyList()),
        )
        recordInteraction(LabCurriculum.lessons[0].id)
    }

    fun stepBpeMergeOnce() {
        val current = _exp01State.value
        val nextPair = TokenizationLabEngine.findNextBestPair(current.inputText, current.merges)
            ?: return
        val updatedMerges = current.merges + nextPair
        _exp01State.value = current.copy(
            merges = updatedMerges,
            result = TokenizationLabEngine.analyze(current.inputText, updatedMerges),
        )
        recordInteraction(LabCurriculum.lessons[0].id)
    }

    fun stepBpeMergeMultiple(steps: Int = 5) {
        var currentMerges = _exp01State.value.merges
        val text = _exp01State.value.inputText
        repeat(steps) {
            val nextPair = TokenizationLabEngine.findNextBestPair(text, currentMerges)
                ?: return@repeat
            currentMerges = currentMerges + nextPair
        }
        _exp01State.update { state ->
            state.copy(
                merges = currentMerges,
                result = TokenizationLabEngine.analyze(text, currentMerges),
            )
        }
        recordInteraction(LabCurriculum.lessons[0].id)
    }

    fun resetBpeMerges() {
        val text = _exp01State.value.inputText
        _exp01State.value = Exp01UiState(
            inputText = text,
            merges = emptyList(),
            result = TokenizationLabEngine.analyze(text, emptyList()),
        )
    }

    // --- EXP-02 Embedding & Positional Encoding Actions ---

    fun selectSemanticWord(wordId: String) {
        _exp02State.update { state ->
            if (wordId == state.wordAId || wordId == state.wordBId) {
                state
            } else if (state.activeSlotIsB) {
                state.copy(wordBId = wordId, activeSlotIsB = false)
            } else {
                state.copy(wordAId = wordId, activeSlotIsB = true)
            }
        }
        recordInteraction(LabCurriculum.lessons[1].id)
    }

    fun selectSemanticPair(wordAId: String, wordBId: String) {
        _exp02State.update { it.copy(wordAId = wordAId, wordBId = wordBId) }
        recordInteraction(LabCurriculum.lessons[1].id)
    }

    fun selectOrderPair(index: Int) {
        _exp02State.update { it.copy(orderPairIndex = index.coerceIn(EmbeddingLabEngine.orderPairs.indices)) }
        recordInteraction(LabCurriculum.lessons[1].id)
    }

    fun togglePositionalEncoding(enabled: Boolean) {
        _exp02State.update { state ->
            state.copy(
                peEnabled = enabled,
                peStrength = if (enabled) state.peStrength.takeIf { it > 0.1f } ?: 1.0f else 0f,
            )
        }
        recordInteraction(LabCurriculum.lessons[1].id)
    }

    fun updatePeStrength(strength: Float) {
        val clamped = strength.coerceIn(0f, 1f)
        _exp02State.update {
            it.copy(
                peEnabled = clamped > 0.02f,
                peStrength = clamped,
            )
        }
    }

    // --- EXP-03 Self-Attention Actions ---

    fun selectAttentionPreset(index: Int) {
        val safeIdx = index.coerceIn(AttentionLabEngine.presets.indices)
        val preset = AttentionLabEngine.presets[safeIdx]
        _exp03State.update { state ->
            state.copy(
                presetIndex = safeIdx,
                selectedQueryIndex = preset.defaultQueryIndex,
                computation = AttentionLabEngine.computeAttention(
                    preset = preset,
                    head = state.selectedHead,
                    causalMask = state.causalMaskEnabled,
                ),
            )
        }
        recordInteraction(LabCurriculum.lessons[2].id)
    }

    fun selectAttentionQuery(tokenIndex: Int) {
        _exp03State.update { state ->
            val maxIdx = (state.preset.tokens.size - 1).coerceAtLeast(0)
            state.copy(selectedQueryIndex = tokenIndex.coerceIn(0, maxIdx))
        }
        recordInteraction(LabCurriculum.lessons[2].id)
    }

    fun selectAttentionHead(head: AttentionHeadRole) {
        _exp03State.update { state ->
            state.copy(
                selectedHead = head,
                computation = AttentionLabEngine.computeAttention(
                    preset = state.preset,
                    head = head,
                    causalMask = state.causalMaskEnabled,
                ),
            )
        }
        recordInteraction(LabCurriculum.lessons[2].id)
    }

    fun toggleCausalMask(enabled: Boolean) {
        _exp03State.update { state ->
            state.copy(
                causalMaskEnabled = enabled,
                computation = AttentionLabEngine.computeAttention(
                    preset = state.preset,
                    head = state.selectedHead,
                    causalMask = enabled,
                ),
            )
        }
        recordInteraction(LabCurriculum.lessons[2].id)
    }

    // --- EXP-04 Softmax, Temperature & Cross-Entropy Loss Actions ---

    fun selectLossScenario(index: Int) {
        val safeIdx = index.coerceIn(LossLabEngine.scenarios.indices)
        val scenario = LossLabEngine.scenarios[safeIdx]
        _exp04State.update { state ->
            state.copy(
                scenarioIndex = safeIdx,
                analysis = LossLabEngine.evaluateSoftmax(scenario, state.temperature),
            )
        }
        recordInteraction(LabCurriculum.lessons[3].id)
    }

    fun updateLossTemperature(temp: Float) {
        val clamped = temp.coerceIn(0.2f, 2.0f)
        _exp04State.update { state ->
            state.copy(
                temperature = clamped,
                analysis = LossLabEngine.evaluateSoftmax(state.scenario, clamped),
            )
        }
    }

    fun updateLossProbeProbability(prob: Float) {
        _exp04State.update { it.copy(probeProbability = prob.coerceIn(0.02f, 0.99f)) }
    }

    // --- EXP-05 Gradient Descent & Real Micro-Overfit Actions ---

    fun updateExp05LearningRate(lr: Float) {
        autoDescentJob?.cancel()
        _exp05State.update {
            it.copy(
                learningRate = lr.coerceIn(0.02f, 0.56f),
                isAutoDescending = false,
            )
        }
    }

    fun stepGradientOnce() {
        val state = _exp05State.value
        if (state.trajectory.size >= 40) return
        val (nextPt, nextStatus) = GradientLabEngine.stepGradientDescent(
            current = state.currentPoint,
            learningRate = state.learningRate,
        )
        _exp05State.update {
            it.copy(
                trajectory = it.trajectory + nextPt,
                status = nextStatus,
            )
        }
        recordInteraction(LabCurriculum.lessons[4].id)
    }

    fun toggleAutoGradientDescent() {
        val current = _exp05State.value
        if (current.isAutoDescending) {
            autoDescentJob?.cancel()
            _exp05State.update { it.copy(isAutoDescending = false) }
            return
        }

        // If already converged or finished, reset first for a fresh run
        if (current.status == DescentStatus.CONVERGED || current.trajectory.size >= 36) {
            resetGradientTerrain()
        }

        autoDescentJob?.cancel()
        _exp05State.update { it.copy(isAutoDescending = true) }
        recordInteraction(LabCurriculum.lessons[4].id)

        autoDescentJob = viewModelScope.launch {
            repeat(28) {
                val s = _exp05State.value
                val (nextPt, nextStatus) = GradientLabEngine.stepGradientDescent(
                    current = s.currentPoint,
                    learningRate = s.learningRate,
                )
                _exp05State.update {
                    it.copy(
                        trajectory = it.trajectory + nextPt,
                        status = nextStatus,
                    )
                }
                if (nextStatus == DescentStatus.CONVERGED) {
                    _exp05State.update { it.copy(isAutoDescending = false) }
                    return@launch
                }
                delay(140L)
            }
            _exp05State.update { it.copy(isAutoDescending = false) }
        }
    }

    fun resetGradientTerrain() {
        autoDescentJob?.cancel()
        _exp05State.update {
            it.copy(
                trajectory = listOf(GradientLabEngine.initialPoint()),
                status = DescentStatus.READY,
                isAutoDescending = false,
            )
        }
    }

    fun selectOverfitPhrase(index: Int) {
        overfitJob?.cancel()
        _exp05State.update {
            it.copy(
                overfitPhraseIndex = index.coerceIn(GradientLabEngine.overfitTargets.indices),
                overfitRecords = emptyList(),
                visibleOverfitCount = 0,
                isRunningOverfit = false,
            )
        }
    }

    fun runMicroOverfitDemo() {
        overfitJob?.cancel()
        val phrase = _exp05State.value.overfitTargetText
        _exp05State.update {
            it.copy(
                isRunningOverfit = true,
                overfitRecords = emptyList(),
                visibleOverfitCount = 0,
            )
        }
        recordInteraction(LabCurriculum.lessons[4].id)

        overfitJob = viewModelScope.launch {
            val steps = withContext(Dispatchers.Default) {
                GradientLabEngine.runMicroOverfitDemo(targetPhrase = phrase, totalSteps = 60)
            }
            _exp05State.update { it.copy(overfitRecords = steps, visibleOverfitCount = 1) }
            for (count in 2..steps.size) {
                delay(75L)
                _exp05State.update { it.copy(visibleOverfitCount = count) }
            }
            _exp05State.update { it.copy(isRunningOverfit = false) }
        }
    }

    // --- EXP-06 Autoregressive Decoding Sandbox Actions ---

    fun selectDecodingPreset(index: Int) {
        autoDecodeJob?.cancel()
        val safeIdx = index.coerceIn(DecodingLabEngine.presets.indices)
        val preset = DecodingLabEngine.presets[safeIdx]
        val state = _exp06State.value
        _exp06State.value = state.copy(
            presetIndex = safeIdx,
            tokens = preset.initialTokens,
            candidates = DecodingLabEngine.computeCandidates(
                presetId = preset.id,
                currentTokens = preset.initialTokens,
                temperature = state.temperature,
                topK = state.topK,
                greedyMode = state.greedyMode,
            ),
            traces = emptyList(),
            isAutoGenerating = false,
        )
        recordInteraction(LabCurriculum.lessons[5].id)
    }

    fun updateDecodingTemperature(temp: Float) {
        val clamped = temp.coerceIn(0.2f, 1.8f)
        _exp06State.update { state ->
            state.copy(
                temperature = clamped,
                candidates = DecodingLabEngine.computeCandidates(
                    presetId = state.preset.id,
                    currentTokens = state.tokens,
                    temperature = clamped,
                    topK = state.topK,
                    greedyMode = state.greedyMode,
                ),
            )
        }
    }

    fun updateDecodingTopK(topK: Int) {
        val clamped = topK.coerceIn(1, 6)
        _exp06State.update { state ->
            state.copy(
                topK = clamped,
                candidates = DecodingLabEngine.computeCandidates(
                    presetId = state.preset.id,
                    currentTokens = state.tokens,
                    temperature = state.temperature,
                    topK = clamped,
                    greedyMode = state.greedyMode,
                ),
            )
        }
    }

    fun toggleGreedyMode(greedy: Boolean) {
        _exp06State.update { state ->
            state.copy(
                greedyMode = greedy,
                candidates = DecodingLabEngine.computeCandidates(
                    presetId = state.preset.id,
                    currentTokens = state.tokens,
                    temperature = state.temperature,
                    topK = state.topK,
                    greedyMode = greedy,
                ),
            )
        }
        recordInteraction(LabCurriculum.lessons[5].id)
    }

    fun stepDecodeOnce() {
        val state = _exp06State.value
        if (state.tokens.size >= 18) return
        val picked = DecodingLabEngine.sampleNext(state.candidates, state.greedyMode) ?: return
        val (cand, rank) = picked
        val updatedTokens = state.tokens + cand.token
        val updatedTrace = state.traces + GeneratedTokenTrace(
            step = state.traces.size + 1,
            token = cand.token,
            sampledProb = cand.samplingProb,
            rankInTopK = rank,
        )
        _exp06State.value = state.copy(
            tokens = updatedTokens,
            traces = updatedTrace,
            candidates = DecodingLabEngine.computeCandidates(
                presetId = state.preset.id,
                currentTokens = updatedTokens,
                temperature = state.temperature,
                topK = state.topK,
                greedyMode = state.greedyMode,
            ),
        )
        recordInteraction(LabCurriculum.lessons[5].id)
    }

    fun autoDecodeSixTokens() {
        autoDecodeJob?.cancel()
        _exp06State.update { it.copy(isAutoGenerating = true) }
        autoDecodeJob = viewModelScope.launch {
            repeat(6) {
                val cur = _exp06State.value
                if (cur.tokens.size >= 18 || cur.tokens.lastOrNull() == "。") {
                    _exp06State.update { it.copy(isAutoGenerating = false) }
                    return@launch
                }
                stepDecodeOnce()
                delay(280L)
            }
            _exp06State.update { it.copy(isAutoGenerating = false) }
        }
    }

    fun resetDecoding() {
        autoDecodeJob?.cancel()
        selectDecodingPreset(_exp06State.value.presetIndex)
    }

    // --- Progress Persistence ---

    fun markCompleted(lessonId: String) {
        viewModelScope.launch {
            repository.markLessonCompleted(lessonId)
        }
    }

    private fun recordInteraction(lessonId: String) {
        viewModelScope.launch {
            repository.recordLessonInteraction(lessonId)
        }
    }

    override fun onCleared() {
        autoDescentJob?.cancel()
        overfitJob?.cancel()
        autoDecodeJob?.cancel()
        super.onCleared()
    }

    companion object {
        fun factory(repository: AILabRepository): ViewModelProvider.Factory {
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return LearnExperimentViewModel(repository) as T
                }
            }
        }
    }
}
