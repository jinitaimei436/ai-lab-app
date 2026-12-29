package com.example.ui.vault

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.TrainingExperimentEntity
import com.example.data.repository.AILabRepository
import com.example.engine.gpt.GeneratedStepDetail
import com.example.engine.gpt.MicroGptConfig
import com.example.engine.gpt.MicroGptModel
import com.example.engine.gpt.MicroTokenizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.random.Random

data class InferenceSandboxUiState(
    val isLoadingModel: Boolean = true,
    val loadError: String? = null,
    val experiment: TrainingExperimentEntity? = null,
    val quickPrompts: List<String> = listOf("明月", "问：", "江湖"),
    val promptInput: String = "明月",
    val temperature: Float = 0.85f,
    val topK: Int = 12,
    val maxNewTokens: Int = 48,
    val isGenerating: Boolean = false,
    val lastPromptUsed: String = "",
    val generatedText: String = "",
    val generatedSteps: List<GeneratedStepDetail> = emptyList(),
    val selectedStepIndex: Int? = null,
    val tokensPerSecond: Float = 0f,
    val generationCount: Int = 0,
)

class InferenceSandboxViewModel(
    private val experimentId: String,
    private val repository: AILabRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(InferenceSandboxUiState())
    val uiState: StateFlow<InferenceSandboxUiState> = _uiState.asStateFlow()

    private var loadedModel: MicroGptModel? = null
    private var loadedTokenizer: MicroTokenizer? = null
    private var generationJob: Job? = null

    init {
        loadModelFromDisk()
    }

    private fun loadModelFromDisk() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingModel = true, loadError = null) }
            val result = withContext(Dispatchers.Default) {
                runCatching {
                    val entity = repository.getExperimentById(experimentId)
                        ?: error("找不到对应的实验档案")
                    val weights = repository.loadWeights(entity.weightFilePath)
                        ?: error("无法读取本地 .bin 权重文件，请确认文件未被清理")
                    val tokenizer = MicroTokenizer.fromJson(entity.vocabJson)
                        ?: error("词表数据损坏，无法解析分词器")
                    val config = MicroGptConfig(
                        vocabSize = entity.vocabSize,
                        dModel = entity.dModel,
                        nLayers = entity.nLayers,
                        nHeads = entity.nHeads,
                        contextLen = entity.contextLen,
                    )
                    if (weights.size != config.totalParams) {
                        error("权重维度不匹配（文件 ${weights.size} != 模型 ${config.totalParams}）")
                    }
                    Triple(entity, tokenizer, MicroGptModel(config = config, initialWeights = weights))
                }
            }

            result.onSuccess { (entity, tokenizer, model) ->
                loadedModel?.close()
                loadedModel = model
                loadedTokenizer = tokenizer

                val extractedTags = Regex("\\[[^\\]]{1,12}]")
                    .findAll(entity.corpusMixSummary)
                    .map { "${it.value}\n" }
                    .distinct()
                    .toList()
                val prompts = (extractedTags + listOf("问：", "明月", "春风", "人工智能")).distinct().take(6)

                _uiState.update {
                    it.copy(
                        isLoadingModel = false,
                        experiment = entity,
                        quickPrompts = prompts,
                        promptInput = prompts.firstOrNull() ?: "明月",
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoadingModel = false,
                        loadError = err.message ?: "模型加载失败",
                    )
                }
            }
        }
    }

    fun updatePrompt(text: String) {
        _uiState.update { it.copy(promptInput = text.take(120)) }
    }

    fun updateTemperature(value: Float) {
        _uiState.update { it.copy(temperature = value.coerceIn(0.2f, 1.8f)) }
    }

    fun updateTopK(value: Int) {
        _uiState.update { it.copy(topK = value.coerceIn(1, 30)) }
    }

    fun updateMaxNewTokens(value: Int) {
        _uiState.update { it.copy(maxNewTokens = value.coerceIn(16, 120)) }
    }

    fun selectStep(index: Int) {
        _uiState.update { state ->
            if (index in state.generatedSteps.indices) {
                state.copy(selectedStepIndex = index)
            } else {
                state
            }
        }
    }

    fun generateText() {
        val model = loadedModel ?: return
        val tokenizer = loadedTokenizer ?: return
        val state = _uiState.value
        if (state.isGenerating) return

        val prompt = state.promptInput.ifEmpty { "明月" }
        generationJob?.cancel()
        generationJob = viewModelScope.launch {
            _uiState.update { it.copy(isGenerating = true) }
            val startMs = System.currentTimeMillis()
            val gen = withContext(Dispatchers.Default) {
                model.generate(
                    tokenizer = tokenizer,
                    prompt = prompt,
                    maxNewTokens = state.maxNewTokens,
                    temperature = state.temperature,
                    topK = state.topK,
                    rng = Random(System.currentTimeMillis()),
                )
            }
            val elapsedSec = ((System.currentTimeMillis() - startMs).coerceAtLeast(1L)) / 1000.0
            val tps = (gen.steps.size / elapsedSec).toFloat()

            _uiState.update {
                it.copy(
                    isGenerating = false,
                    lastPromptUsed = gen.promptText,
                    generatedText = gen.generatedText,
                    generatedSteps = gen.steps,
                    selectedStepIndex = if (gen.steps.isNotEmpty()) 0 else null,
                    tokensPerSecond = tps,
                    generationCount = it.generationCount + 1,
                )
            }
        }
    }

    override fun onCleared() {
        generationJob?.cancel()
        loadedModel?.close()
        loadedModel = null
        super.onCleared()
    }

    companion object {
        fun factory(
            experimentId: String,
            repository: AILabRepository,
        ): ViewModelProvider.Factory {
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return InferenceSandboxViewModel(experimentId, repository) as T
                }
            }
        }
    }
}
