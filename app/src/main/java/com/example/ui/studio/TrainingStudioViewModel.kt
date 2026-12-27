package com.example.ui.studio

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.CorpusEntity
import com.example.data.local.TrainingExperimentEntity
import com.example.data.model.ChinchillaVolumeAnalyzer
import com.example.data.model.CorpusMixStrategy
import com.example.data.model.CorpusVolumeDiagnosis
import com.example.data.model.LossPoint
import com.example.data.model.ModelArchitecturePreset
import com.example.data.model.ModelPresets
import com.example.data.model.TrainingSnapshot
import com.example.data.model.TrainingStatus
import com.example.data.model.TransformerParamBreakdown
import com.example.data.model.ValLossPoint
import com.example.data.repository.AILabRepository
import com.example.engine.corpus.CorpusAssemblyResult
import com.example.engine.corpus.CorpusHealthReport
import com.example.engine.corpus.CorpusModuleInput
import com.example.engine.corpus.CorpusModuleRule
import com.example.engine.corpus.CorpusPipelineConfig
import com.example.engine.corpus.CorpusPreprocessorEngine
import com.example.engine.gpt.MicroGptConfig
import com.example.engine.gpt.MicroGptModel
import com.example.engine.gpt.MicroTokenizer
import com.example.engine.gpt.ModularCorpusDataset
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.math.exp
import kotlin.random.Random

enum class StudioTab(val label: String) {
    CONFIGURE("配置与语料混合"),
    MONITOR("实时训练监控"),
}

data class StudioConfigState(
    val experimentName: String = "微型GPT实验-01",
    val selectedPresetId: String = ModelPresets.all.first().id,
    val dModel: Int = ModelPresets.all.first().dModel,
    val nLayers: Int = ModelPresets.all.first().nLayers,
    val nHeads: Int = ModelPresets.all.first().nHeads,
    val contextLen: Int = ModelPresets.all.first().contextLen,
    val learningRate: Float = ModelPresets.all.first().defaultLearningRate,
    val targetSteps: Int = 400,
    val mixStrategy: CorpusMixStrategy = CorpusMixStrategy.WEIGHTED_SAMPLING,
    /** Map of corpusId -> relative mix weight in [0.1f..1.0f]. Presence means selected. */
    val selectedCorpusWeights: Map<String, Float> = emptyMap(),
    /** Per-module Corpus_Tool rules (tag, repeat, split_mode, separator, field, template). */
    val moduleRules: Map<String, CorpusModuleRule> = emptyMap(),
    /** Global Corpus_Tool cleaning, deduplication, boundary & anti-leakage split config. */
    val pipelineConfig: CorpusPipelineConfig = CorpusPipelineConfig(),
    val keepScreenOn: Boolean = true,
)

data class TrainingMonitorState(
    val status: TrainingStatus = TrainingStatus.IDLE,
    val isPreparing: Boolean = false,
    val statusBanner: String? = null,
    val activeExperimentId: String? = null,
    val activeExperimentName: String = "",
    val mixSummary: String = "",
    val totalParams: Long = 0L,
    val vocabSize: Int = 0,
    val completedSteps: Int = 0,
    val targetSteps: Int = 400,
    val currentTrainLoss: Float = 0f,
    val smoothedTrainLoss: Float = 0f,
    val bestTrainLoss: Float = Float.MAX_VALUE,
    val currentValLoss: Float = 0f,
    val effectiveLr: Float = 0f,
    val tokensPerSec: Float = 0f,
    val elapsedMillis: Long = 0L,
    val tokensProcessed: Long = 0L,
    val totalTrainCorpusTokens: Long = 1L,
    val layerGradNorms: List<Float> = emptyList(),
    val globalGradNorm: Float = 0f,
    val lossHistory: List<LossPoint> = emptyList(),
    val valLossHistory: List<ValLossPoint> = emptyList(),
    val snapshots: List<TrainingSnapshot> = emptyList(),
    val lastSavedStep: Int = 0,
) {
    val perplexity: Float
        get() = if (smoothedTrainLoss > 0f) exp(smoothedTrainLoss.coerceAtMost(12f).toDouble()).toFloat() else 0f

    val epochsProcessed: Float
        get() = if (totalTrainCorpusTokens > 0L) {
            tokensProcessed.toFloat() / totalTrainCorpusTokens.toFloat()
        } else {
            0f
        }

    val progressFraction: Float
        get() = if (targetSteps > 0) (completedSteps.toFloat() / targetSteps.toFloat()).coerceIn(0f, 1f) else 0f

    val estimatedRemainingMillis: Long
        get() {
            if (status != TrainingStatus.TRAINING || completedSteps <= 2 || elapsedMillis <= 0L) return 0L
            val remainingSteps = (targetSteps - completedSteps).coerceAtLeast(0)
            val msPerStep = elapsedMillis.toDouble() / completedSteps.toDouble()
            return (remainingSteps * msPerStep).toLong()
        }
}

data class TrainingStudioUiState(
    val activeTab: StudioTab = StudioTab.CONFIGURE,
    val allCorpora: List<CorpusEntity> = emptyList(),
    val config: StudioConfigState = StudioConfigState(),
    val monitor: TrainingMonitorState = TrainingMonitorState(),
    val importStatusMessage: String? = null,
    val isImportingFiles: Boolean = false,
    val healthReport: CorpusHealthReport? = null,
    val isRunningHealthCheck: Boolean = false,
) {
    val selectedCorpora: List<Pair<CorpusEntity, Float>>
        get() {
            val map = config.selectedCorpusWeights
            val matched = allCorpora.mapNotNull { c ->
                map[c.id]?.let { w -> c to w }
            }
            return if (matched.isNotEmpty()) {
                matched
            } else {
                allCorpora.firstOrNull()?.let { listOf(it to 1f) } ?: emptyList()
            }
        }

    val normalizedSelectedCorpora: List<Pair<CorpusEntity, Float>>
        get() {
            val list = selectedCorpora
            val sum = list.sumOf { it.second.toDouble().coerceAtLeast(0.05) }.coerceAtLeast(0.05)
            return list.map { (c, w) -> c to (w.coerceAtLeast(0.05f) / sum.toFloat()) }
        }

    val combinedCharCount: Long
        get() = selectedCorpora.sumOf { it.first.charCount.toLong() }

    val estimatedVocabSize: Int
        get() {
            val selected = selectedCorpora
            if (selected.isEmpty()) return 400
            // Approximate union of unique characters capped cleanly at MicroTokenizer.DEFAULT_MAX_VOCAB
            val maxSingle = selected.maxOf { it.first.uniqueCharCount }
            val extra = selected.drop(1).sumOf { (it.first.uniqueCharCount * 0.35).toInt() }
            return (maxSingle + extra + MicroTokenizer.SPECIAL_COUNT)
                .coerceIn(64, MicroTokenizer.DEFAULT_MAX_VOCAB)
        }

    val paramBreakdown: TransformerParamBreakdown
        get() = ModelPresets.calculateParamBreakdown(
            vocabSize = estimatedVocabSize,
            dModel = config.dModel,
            nLayers = config.nLayers,
            contextLen = config.contextLen,
        )

    val volumeDiagnosis: CorpusVolumeDiagnosis
        get() = ChinchillaVolumeAnalyzer.analyze(
            totalTokens = combinedCharCount,
            modelParams = paramBreakdown.totalParams,
        )

    val estimatedRunDurationLabel: String
        get() = ChinchillaVolumeAnalyzer.estimateDurationForSteps(
            targetSteps = config.targetSteps,
            contextLen = config.contextLen,
            modelParams = paramBreakdown.totalParams,
        )
}

class TrainingStudioViewModel(
    private val repository: AILabRepository,
) : ViewModel() {

    private val activeTab = MutableStateFlow(StudioTab.CONFIGURE)
    private val configState = MutableStateFlow(StudioConfigState())
    private val monitorState = MutableStateFlow(TrainingMonitorState())
    private val importMessage = MutableStateFlow<String?>(null)
    private val isImporting = MutableStateFlow(false)
    private val healthReportState = MutableStateFlow<CorpusHealthReport?>(null)
    private val isRunningHealth = MutableStateFlow(false)
    private var lastAssemblyResult: CorpusAssemblyResult? = null

    private var trainingJob: Job? = null
    private var activeModel: MicroGptModel? = null
    private var activeDataset: ModularCorpusDataset? = null
    private var activeExperimentEntity: TrainingExperimentEntity? = null

    val uiState: StateFlow<TrainingStudioUiState> = combine(
        activeTab,
        repository.corpora,
        configState,
        monitorState,
        combine(
            importMessage,
            isImporting,
            healthReportState,
            isRunningHealth,
        ) { msg, busy, report, checking ->
            AuxStudioStatus(msg, busy, report, checking)
        },
    ) { tab, corpora, cfg, mon, aux ->
        val effectiveCfg = if (cfg.selectedCorpusWeights.isEmpty() && corpora.isNotEmpty()) {
            cfg.copy(selectedCorpusWeights = mapOf(corpora.first().id to 1.0f))
        } else {
            cfg
        }
        TrainingStudioUiState(
            activeTab = tab,
            allCorpora = corpora,
            config = effectiveCfg,
            monitor = mon,
            importStatusMessage = aux.importMsg,
            isImportingFiles = aux.isImporting,
            healthReport = aux.healthReport,
            isRunningHealthCheck = aux.isRunningHealth,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = TrainingStudioUiState(),
    )

    private data class AuxStudioStatus(
        val importMsg: String?,
        val isImporting: Boolean,
        val healthReport: CorpusHealthReport?,
        val isRunningHealth: Boolean,
    )

    fun switchTab(tab: StudioTab) {
        activeTab.value = tab
    }

    fun dismissImportBanner() {
        importMessage.value = null
    }

    // --- Modular Corpus Selection & Mixer Controls ---

    fun toggleCorpusSelection(corpusId: String) {
        val currentMap = uiState.value.config.selectedCorpusWeights.toMutableMap()
        if (currentMap.containsKey(corpusId)) {
            if (currentMap.size > 1) {
                currentMap.remove(corpusId)
            }
        } else {
            currentMap[corpusId] = 0.5f
        }
        configState.update { it.copy(selectedCorpusWeights = currentMap) }
    }

    fun updateCorpusWeight(corpusId: String, weight: Float) {
        val currentMap = uiState.value.config.selectedCorpusWeights.toMutableMap()
        if (currentMap.containsKey(corpusId)) {
            currentMap[corpusId] = weight.coerceIn(0.1f, 1.0f)
            configState.update { it.copy(selectedCorpusWeights = currentMap) }
        }
    }

    fun selectMixStrategy(strategy: CorpusMixStrategy) {
        configState.update { it.copy(mixStrategy = strategy) }
    }

    fun updateModuleRule(corpusId: String, rule: CorpusModuleRule) {
        configState.update { cfg ->
            val updatedRules = cfg.moduleRules.toMutableMap()
            updatedRules[corpusId] = rule
            val updatedWeights = cfg.selectedCorpusWeights.toMutableMap()
            if (updatedWeights.containsKey(corpusId)) {
                updatedWeights[corpusId] = (rule.repeatFactor / 3.0f).coerceIn(0.1f, 1.0f)
            }
            cfg.copy(moduleRules = updatedRules, selectedCorpusWeights = updatedWeights)
        }
    }

    fun updatePipelineConfig(transform: (CorpusPipelineConfig) -> CorpusPipelineConfig) {
        configState.update { cfg -> cfg.copy(pipelineConfig = transform(cfg.pipelineConfig)) }
    }

    fun dismissHealthReport() {
        healthReportState.value = null
    }

    fun runCorpusHealthCheck() {
        val currentUi = uiState.value
        val selected = currentUi.selectedCorpora
        if (selected.isEmpty()) {
            importMessage.value = "请至少选择 1 个语料模块再执行体检"
            return
        }
        viewModelScope.launch {
            isRunningHealth.value = true
            val result = withContext(Dispatchers.Default) {
                runCatching { assembleSelectedCorpora(currentUi) }
            }
            result.onSuccess { assembly ->
                lastAssemblyResult = assembly
                healthReportState.value = assembly.healthReport
            }.onFailure { err ->
                importMessage.value = "语料体检失败：${err.message ?: "无法解析语料内容"}"
            }
            isRunningHealth.value = false
        }
    }

    fun exportAssembledSplit(context: Context, uri: Uri, isValidation: Boolean) {
        val assembly = lastAssemblyResult
        if (assembly == null) {
            importMessage.value = "请先点击「一键语料体检」生成拼装语料后再导出"
            return
        }
        viewModelScope.launch {
            val content = if (isValidation) assembly.valText else assembly.trainText
            val label = if (isValidation) "val.txt" else "train.txt"
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(content.toByteArray(Charsets.UTF_8))
                        out.flush()
                    } ?: error("无法打开写入流")
                }.isSuccess
            }
            importMessage.value = if (ok) {
                "已成功导出 $label（UTF-8 无 BOM / LF，共 ${content.length} 字）"
            } else {
                "导出 $label 失败，请重试"
            }
        }
    }

    private suspend fun assembleSelectedCorpora(currentUi: TrainingStudioUiState): CorpusAssemblyResult {
        val cfg = currentUi.config
        val inputs = currentUi.selectedCorpora.map { (corpus, weight) ->
            val rawRule = cfg.moduleRules[corpus.id] ?: CorpusModuleRule(
                repeatFactor = if (currentUi.selectedCorpora.size == 1) 1.0f else (weight * 2.0f).coerceIn(0.25f, 3.0f),
            )
            val formatHint = if (corpus.filePath.isNotBlank()) corpus.filePath else corpus.category
            CorpusModuleInput(
                id = corpus.id,
                name = corpus.title,
                fileFormatHint = formatHint,
                rawContent = repository.readFullCorpusText(corpus),
                rule = rawRule,
            )
        }
        return CorpusPreprocessorEngine.runModularPipeline(
            modules = inputs,
            pipelineConfig = cfg.pipelineConfig,
        )
    }

    /**
     * Imports one or multiple AI-ready local training files (.txt, .jsonl, .md, .csv) via SAF
     * and automatically activates them inside the modular corpus mixer.
     */
    fun importCorpusFiles(context: Context, uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            isImporting.value = true
            importMessage.value = null
            var importedCount = 0
            var totalChars = 0L
            val newlyAddedIds = mutableListOf<String>()
            var lastError: String? = null

            withContext(Dispatchers.IO) {
                for (uri in uris) {
                    runCatching {
                        val fileName = resolveDisplayName(context, uri)
                        context.contentResolver.openInputStream(uri)?.use { stream ->
                            val entity = repository.importCorpusFromStream(fileName, stream)
                            if (entity.charCount < 20) {
                                repository.deleteCustomCorpus(entity)
                                error("文件「$fileName」内容过短（少于 20 字），已跳过")
                            }
                            importedCount++
                            totalChars += entity.charCount
                            newlyAddedIds.add(entity.id)
                        } ?: error("无法读取文件「$fileName」")
                    }.onFailure { err ->
                        lastError = err.message ?: "部分文件读取失败"
                    }
                }
            }

            if (newlyAddedIds.isNotEmpty()) {
                val updatedMap = uiState.value.config.selectedCorpusWeights.toMutableMap()
                newlyAddedIds.forEach { id -> updatedMap[id] = 1.0f }
                configState.update { it.copy(selectedCorpusWeights = updatedMap) }
            }

            importMessage.value = when {
                importedCount > 0 && lastError == null ->
                    "已成功导入 $importedCount 个语料模块（共 ${ModelPresets.formatTokenCount(totalChars)}），并自动加入混合器"
                importedCount > 0 && lastError != null ->
                    "已导入 $importedCount 个语料模块，另有提示：$lastError"
                else -> lastError ?: "未导入有效语料文件，请确认文件为 UTF-8 文本或 JSONL"
            }
            isImporting.value = false
        }
    }

    fun addPastedCorpus(title: String, rawContent: String) {
        val cleaned = rawContent.trim()
        if (cleaned.length < 20) {
            importMessage.value = "粘贴的文本过短，请至少输入 20 个字符"
            return
        }
        viewModelScope.launch {
            val entity = repository.addPastedCorpus(title = title, content = cleaned)
            val updatedMap = uiState.value.config.selectedCorpusWeights.toMutableMap()
            updatedMap[entity.id] = 1.0f
            configState.update { it.copy(selectedCorpusWeights = updatedMap) }
            importMessage.value = "已创建语料模块「${entity.title}」（${ModelPresets.formatTokenCount(entity.charCount.toLong())}）"
        }
    }

    fun deleteCustomCorpus(corpus: CorpusEntity) {
        viewModelScope.launch {
            repository.deleteCustomCorpus(corpus)
            val updatedMap = uiState.value.config.selectedCorpusWeights.toMutableMap()
            updatedMap.remove(corpus.id)
            configState.update { it.copy(selectedCorpusWeights = updatedMap) }
        }
    }

    // --- Architecture & Training Config Controls ---

    fun updateExperimentName(name: String) {
        configState.update { it.copy(experimentName = name.take(36)) }
    }

    fun applyPreset(preset: ModelArchitecturePreset) {
        configState.update {
            it.copy(
                selectedPresetId = preset.id,
                dModel = preset.dModel,
                nLayers = preset.nLayers,
                nHeads = preset.nHeads,
                contextLen = preset.contextLen,
                learningRate = preset.defaultLearningRate,
                targetSteps = preset.defaultSteps,
            )
        }
    }

    fun updateDModel(dModel: Int) {
        configState.update { cfg ->
            cfg.copy(
                selectedPresetId = "custom",
                dModel = dModel,
                nHeads = ModelPresets.nearestValidHeads(dModel, cfg.nHeads),
            )
        }
    }

    fun updateNLayers(nLayers: Int) {
        configState.update { it.copy(selectedPresetId = "custom", nLayers = nLayers.coerceIn(2, 6)) }
    }

    fun updateNHeads(nHeads: Int) {
        configState.update { cfg ->
            cfg.copy(
                selectedPresetId = "custom",
                nHeads = ModelPresets.nearestValidHeads(cfg.dModel, nHeads),
            )
        }
    }

    fun updateContextLen(contextLen: Int) {
        configState.update { it.copy(selectedPresetId = "custom", contextLen = contextLen.coerceIn(24, 64)) }
    }

    fun updateLearningRate(lr: Float) {
        configState.update { it.copy(learningRate = lr.coerceIn(3e-4f, 6e-3f)) }
    }

    fun updateTargetSteps(steps: Int) {
        configState.update { it.copy(targetSteps = steps.coerceIn(50, 15_000)) }
    }

    fun toggleKeepScreenOn(enabled: Boolean) {
        configState.update { it.copy(keepScreenOn = enabled) }
    }

    // --- Real Multi-Core 1M–2M Training Execution ---

    fun startFreshTraining() {
        val currentUi = uiState.value
        val selected = currentUi.selectedCorpora
        if (selected.isEmpty()) {
            importMessage.value = "请至少选择 1 个语料模块再开始训练"
            return
        }

        trainingJob?.cancel()
        activeModel?.close()
        activeModel = null
        activeDataset = null

        val cfg = currentUi.config
        val expId = "exp_${UUID.randomUUID().toString().take(8)}"
        val expName = cfg.experimentName.trim().ifBlank { "微型GPT-${ModelPresets.formatParamCount(currentUi.paramBreakdown.totalParams)}" }

        activeTab.value = StudioTab.MONITOR
        monitorState.value = TrainingMonitorState(
            status = TrainingStatus.TRAINING,
            isPreparing = true,
            statusBanner = "正在分词并构建模块化混合语料数据集...",
            activeExperimentId = expId,
            activeExperimentName = expName,
            targetSteps = cfg.targetSteps,
        )

        trainingJob = viewModelScope.launch(Dispatchers.Default) {
            try {
                val usePreprocessPipeline = cfg.pipelineConfig.enabled && currentUi.combinedCharCount <= 8_000_000L
                val dataset = if (usePreprocessPipeline) {
                    val assembly = assembleSelectedCorpora(currentUi)
                    lastAssemblyResult = assembly
                    if (assembly.trainText.length >= 64) {
                        ModularCorpusDataset.buildFromAssembly(
                            assembly = assembly,
                            strategy = cfg.mixStrategy,
                        )
                    } else {
                        ModularCorpusDataset.build(
                            corporaWithWeights = selected,
                            strategy = cfg.mixStrategy,
                            repository = repository,
                        )
                    }
                } else {
                    ModularCorpusDataset.build(
                        corporaWithWeights = selected,
                        strategy = cfg.mixStrategy,
                        repository = repository,
                    )
                }
                activeDataset = dataset

                val gptConfig = MicroGptConfig(
                    vocabSize = dataset.tokenizer.vocabSize,
                    dModel = cfg.dModel,
                    nLayers = cfg.nLayers,
                    nHeads = cfg.nHeads,
                    contextLen = cfg.contextLen,
                )

                val model = MicroGptModel(config = gptConfig)
                activeModel = model

                val primaryCorpus = selected.first().first
                val initialEntity = TrainingExperimentEntity(
                    id = expId,
                    name = expName,
                    corpusId = primaryCorpus.id,
                    corpusTitle = if (selected.size == 1) primaryCorpus.title else "混合语料 (${selected.size}模块)",
                    corpusMixSummary = dataset.mixSummary,
                    vocabSize = gptConfig.vocabSize,
                    dModel = gptConfig.dModel,
                    nLayers = gptConfig.nLayers,
                    nHeads = gptConfig.nHeads,
                    contextLen = gptConfig.contextLen,
                    totalParams = gptConfig.totalParams.toLong(),
                    learningRate = cfg.learningRate,
                    targetSteps = cfg.targetSteps,
                    completedSteps = 0,
                    currentLoss = 0f,
                    bestLoss = Float.MAX_VALUE,
                    currentValLoss = 0f,
                    lossHistoryJson = "[]",
                    valLossHistoryJson = "[]",
                    snapshotsJson = "[]",
                    vocabJson = dataset.tokenizer.toJson(),
                    weightFilePath = "",
                    status = TrainingStatus.TRAINING.name,
                )
                activeExperimentEntity = initialEntity

                monitorState.update {
                    it.copy(
                        isPreparing = false,
                        statusBanner = "模型初始化完成（${ModelPresets.formatParamCount(gptConfig.totalParams.toLong())} 参数），正在多核训练...",
                        mixSummary = dataset.mixSummary,
                        totalParams = gptConfig.totalParams.toLong(),
                        vocabSize = gptConfig.vocabSize,
                        totalTrainCorpusTokens = dataset.totalTrainTokens.coerceAtLeast(1L),
                    )
                }

                runTrainingLoop(
                    model = model,
                    dataset = dataset,
                    entity = initialEntity,
                    startStep = 0,
                    targetSteps = cfg.targetSteps,
                    baseLr = cfg.learningRate,
                    priorElapsedMillis = 0L,
                    priorLossHistory = mutableListOf(),
                    priorValHistory = mutableListOf(),
                    priorSnapshots = mutableListOf(),
                    priorBestLoss = Float.MAX_VALUE,
                )
            } catch (_: CancellationException) {
                // Handled gracefully by pause / stop
            } catch (e: Throwable) {
                monitorState.update {
                    it.copy(
                        status = TrainingStatus.PAUSED,
                        isPreparing = false,
                        statusBanner = "训练中断：${e.message ?: "未知计算错误"}",
                    )
                }
            }
        }
    }

    fun pauseTraining() {
        val current = monitorState.value
        if (current.status != TrainingStatus.TRAINING) return
        trainingJob?.cancel()
        viewModelScope.launch {
            persistCurrentCheckpoint(TrainingStatus.PAUSED, "已安全暂停并保存断点权重，可随时继续训练")
        }
    }

    fun resumeActiveTraining() {
        val model = activeModel
        val dataset = activeDataset
        val entity = activeExperimentEntity
        val current = monitorState.value
        if (model == null || dataset == null || entity == null) {
            startFreshTraining()
            return
        }
        if (current.status == TrainingStatus.TRAINING) return

        // If user already reached targetSteps, extend by +200 steps automatically when resuming!
        val nextTarget = if (current.completedSteps >= current.targetSteps) {
            current.targetSteps + 200
        } else {
            current.targetSteps
        }
        val baseLr = uiState.value.config.learningRate

        monitorState.update {
            it.copy(
                status = TrainingStatus.TRAINING,
                targetSteps = nextTarget,
                statusBanner = "正在从 Step ${current.completedSteps} 续训...",
            )
        }

        trainingJob = viewModelScope.launch(Dispatchers.Default) {
            try {
                runTrainingLoop(
                    model = model,
                    dataset = dataset,
                    entity = entity.copy(targetSteps = nextTarget),
                    startStep = current.completedSteps,
                    targetSteps = nextTarget,
                    baseLr = baseLr,
                    priorElapsedMillis = current.elapsedMillis,
                    priorLossHistory = current.lossHistory.toMutableList(),
                    priorValHistory = current.valLossHistory.toMutableList(),
                    priorSnapshots = current.snapshots.toMutableList(),
                    priorBestLoss = current.bestTrainLoss,
                )
            } catch (_: CancellationException) {
                // Handled by pause/stop
            }
        }
    }

    fun stopAndSaveTraining() {
        trainingJob?.cancel()
        viewModelScope.launch {
            persistCurrentCheckpoint(TrainingStatus.COMPLETED, "训练已结束并完整归档至「模型档案库」")
            activeModel?.close()
            activeModel = null
        }
    }

    /**
     * Loads a previously saved experiment checkpoint from Room + .bin weights so the user
     * can seamlessly resume a multi-session 30-60 minute training run from Model Vault.
     */
    fun loadSavedExperimentForResume(experimentId: String) {
        trainingJob?.cancel()
        activeModel?.close()
        activeModel = null
        activeDataset = null

        activeTab.value = StudioTab.MONITOR
        monitorState.value = TrainingMonitorState(
            status = TrainingStatus.PAUSED,
            isPreparing = true,
            statusBanner = "正在加载本地二进制权重文件与历史曲线...",
            activeExperimentId = experimentId,
        )

        viewModelScope.launch(Dispatchers.Default) {
            val entity = repository.getExperimentById(experimentId)
            val weights = entity?.let { repository.loadWeights(it.weightFilePath) }
            val tokenizer = entity?.let { MicroTokenizer.fromJson(it.vocabJson) }

            if (entity == null || weights == null || tokenizer == null) {
                monitorState.update {
                    it.copy(
                        isPreparing = false,
                        status = TrainingStatus.IDLE,
                        statusBanner = "未能加载模型权重文件，可能已被清理",
                    )
                }
                return@launch
            }

            val corpus = repository.getCorpusById(entity.corpusId)
                ?: uiState.value.allCorpora.firstOrNull()
            if (corpus == null) {
                monitorState.update {
                    it.copy(isPreparing = false, statusBanner = "未找到对应训练语料")
                }
                return@launch
            }

            val dataset = ModularCorpusDataset.build(
                corporaWithWeights = listOf(corpus to 1f),
                strategy = CorpusMixStrategy.WEIGHTED_SAMPLING,
                repository = repository,
                existingTokenizer = tokenizer,
            )
            val gptConfig = MicroGptConfig(
                vocabSize = entity.vocabSize,
                dModel = entity.dModel,
                nLayers = entity.nLayers,
                nHeads = entity.nHeads,
                contextLen = entity.contextLen,
            )
            val model = MicroGptModel(config = gptConfig, initialWeights = weights)

            activeDataset = dataset
            activeModel = model
            activeExperimentEntity = entity

            val lossHist = AILabRepository.decodeLossHistory(entity.lossHistoryJson)
            val valHist = AILabRepository.decodeValLossHistory(entity.valLossHistoryJson)
            val snaps = AILabRepository.decodeSnapshots(entity.snapshotsJson)

            monitorState.update {
                it.copy(
                    status = TrainingStatus.PAUSED,
                    isPreparing = false,
                    statusBanner = "已加载「${entity.name}」（Step ${entity.completedSteps}），点击继续即可断点续训",
                    activeExperimentId = entity.id,
                    activeExperimentName = entity.name,
                    mixSummary = entity.corpusMixSummary.ifBlank { entity.corpusTitle },
                    totalParams = entity.totalParams,
                    vocabSize = entity.vocabSize,
                    completedSteps = entity.completedSteps,
                    targetSteps = entity.targetSteps,
                    currentTrainLoss = entity.currentLoss,
                    smoothedTrainLoss = lossHist.lastOrNull()?.smoothedLoss ?: entity.currentLoss,
                    bestTrainLoss = entity.bestLoss,
                    currentValLoss = entity.currentValLoss,
                    totalTrainCorpusTokens = dataset.totalTrainTokens.coerceAtLeast(1L),
                    tokensProcessed = entity.completedSteps.toLong() * entity.contextLen.toLong(),
                    lossHistory = lossHist,
                    valLossHistory = valHist,
                    snapshots = snaps,
                    lastSavedStep = entity.completedSteps,
                )
            }
        }
    }

    private suspend fun runTrainingLoop(
        model: MicroGptModel,
        dataset: ModularCorpusDataset,
        entity: TrainingExperimentEntity,
        startStep: Int,
        targetSteps: Int,
        baseLr: Float,
        priorElapsedMillis: Long,
        priorLossHistory: MutableList<LossPoint>,
        priorValHistory: MutableList<ValLossPoint>,
        priorSnapshots: MutableList<TrainingSnapshot>,
        priorBestLoss: Float,
    ) {
        val rng = Random(System.currentTimeMillis())
        val seqLen = model.config.contextLen
        val inputBuf = IntArray(seqLen)
        val targetBuf = IntArray(seqLen)
        val valInBuf = IntArray(seqLen)
        val valOutBuf = IntArray(seqLen)

        val sessionStartMs = System.currentTimeMillis()
        var sessionTokens = 0L
        var smoothedLoss = priorLossHistory.lastOrNull()?.smoothedLoss ?: 0f
        var bestLoss = priorBestLoss
        var latestValLoss = priorValHistory.lastOrNull()?.valLoss ?: 0f
        var lastUiEmitMs = 0L

        val valEvery = when {
            targetSteps >= 3000 -> 25
            targetSteps >= 800 -> 15
            else -> 10
        }
        val snapEvery = when {
            targetSteps >= 3000 -> 100
            targetSteps >= 800 -> 40
            else -> 20
        }
        val checkpointEvery = 40

        // Capture a Step-0 baseline preview right before optimization begins
        if (startStep == 0 && priorSnapshots.isEmpty()) {
            val seed = dataset.samplePromptSeed(4, rng)
            val gen = model.generate(dataset.tokenizer, seed, maxNewTokens = 26, temperature = 0.9f, topK = 10, rng = rng)
            priorSnapshots.add(TrainingSnapshot(0, 0f, "${gen.promptText}${gen.generatedText}"))
        }

        for (step in (startStep + 1)..targetSteps) {
            if (!kotlinx.coroutines.currentCoroutineContext().isActive) return

            val actualLen = dataset.sampleTrainWindow(seqLen, inputBuf, targetBuf, rng)
            val stepRes = model.trainStep(
                inputIds = inputBuf,
                targetIds = targetBuf,
                seqLen = actualLen,
                baseLr = baseLr,
                currentStep = step,
                totalSteps = targetSteps,
            )

            sessionTokens += actualLen
            val rawLoss = stepRes.loss
            smoothedLoss = if (smoothedLoss <= 0f) rawLoss else 0.88f * smoothedLoss + 0.12f * rawLoss
            if (rawLoss < bestLoss) bestLoss = rawLoss

            priorLossHistory.add(LossPoint(step = step, loss = rawLoss, smoothedLoss = smoothedLoss))
            if (priorLossHistory.size > 320) {
                downsampleInPlace(priorLossHistory)
            }

            // Periodic validation evaluation (average of 3 random validation windows)
            if (step == 1 || step % valEvery == 0 || step == targetSteps) {
                var valSum = 0f
                val valSamples = 3
                repeat(valSamples) {
                    val vLen = dataset.sampleValWindow(seqLen, valInBuf, valOutBuf, rng)
                    valSum += model.evaluateLoss(valInBuf, valOutBuf, vLen)
                }
                latestValLoss = valSum / valSamples
                priorValHistory.add(ValLossPoint(step = step, valLoss = latestValLoss))
                if (priorValHistory.size > 160) {
                    downsampleValInPlace(priorValHistory)
                }
            }

            // Periodic live growth snapshot generation
            if (step == 10 || step % snapEvery == 0 || step == targetSteps) {
                val seed = dataset.samplePromptSeed(4, rng)
                val gen = model.generate(
                    tokenizer = dataset.tokenizer,
                    prompt = seed,
                    maxNewTokens = 28,
                    temperature = 0.8f,
                    topK = 10,
                    rng = rng,
                )
                priorSnapshots.add(
                    TrainingSnapshot(
                        step = step,
                        loss = smoothedLoss,
                        sampleText = "${gen.promptText}${gen.generatedText}",
                    ),
                )
                if (priorSnapshots.size > 18) {
                    priorSnapshots.removeAt(1) // Keep Step 0 baseline + latest 17
                }
            }

            val now = System.currentTimeMillis()
            val totalElapsed = priorElapsedMillis + (now - sessionStartMs)
            val sessionSec = ((now - sessionStartMs).coerceAtLeast(1L)) / 1000.0
            val tokPerSec = (sessionTokens / sessionSec).toFloat()

            // Auto-checkpoint to disk every N steps for safe 30-60 minute long runs
            var savedStep = monitorState.value.lastSavedStep
            if (step % checkpointEvery == 0 || step == targetSteps) {
                val checkpointEntity = entity.copy(
                    completedSteps = step,
                    currentLoss = rawLoss,
                    bestLoss = bestLoss,
                    currentValLoss = latestValLoss,
                    lossHistoryJson = AILabRepository.encodeLossHistory(priorLossHistory),
                    valLossHistoryJson = AILabRepository.encodeValLossHistory(priorValHistory),
                    snapshotsJson = AILabRepository.encodeSnapshots(priorSnapshots),
                    status = if (step == targetSteps) TrainingStatus.COMPLETED.name else TrainingStatus.TRAINING.name,
                )
                activeExperimentEntity = repository.saveExperimentWithWeights(checkpointEntity, model.params)
                savedStep = step
            }

            // Throttle UI state emission (~120ms) so Compose stays 60fps smooth
            if (now - lastUiEmitMs >= 120L || step == 1 || step == targetSteps || step % valEvery == 0) {
                lastUiEmitMs = now
                monitorState.update {
                    it.copy(
                        status = if (step == targetSteps) TrainingStatus.COMPLETED else TrainingStatus.TRAINING,
                        statusBanner = if (step == targetSteps) {
                            "训练圆满完成！权重与曲线已归档至「模型档案库」"
                        } else {
                            "自动断点保护运行中 · 上次落盘 Step $savedStep"
                        },
                        completedSteps = step,
                        currentTrainLoss = rawLoss,
                        smoothedTrainLoss = smoothedLoss,
                        bestTrainLoss = bestLoss,
                        currentValLoss = latestValLoss,
                        effectiveLr = stepRes.effectiveLr,
                        tokensPerSec = tokPerSec,
                        elapsedMillis = totalElapsed,
                        tokensProcessed = step.toLong() * seqLen.toLong(),
                        layerGradNorms = stepRes.layerGradNorms.toList(),
                        globalGradNorm = stepRes.globalGradNorm,
                        lossHistory = priorLossHistory.toList(),
                        valLossHistory = priorValHistory.toList(),
                        snapshots = priorSnapshots.toList(),
                        lastSavedStep = savedStep,
                    )
                }
            }
        }
    }

    private suspend fun persistCurrentCheckpoint(newStatus: TrainingStatus, banner: String) {
        val model = activeModel
        val entity = activeExperimentEntity
        val mon = monitorState.value
        if (model != null && entity != null && mon.completedSteps > 0) {
            val updated = entity.copy(
                completedSteps = mon.completedSteps,
                currentLoss = mon.currentTrainLoss,
                bestLoss = if (mon.bestTrainLoss < Float.MAX_VALUE) mon.bestTrainLoss else mon.currentTrainLoss,
                currentValLoss = mon.currentValLoss,
                lossHistoryJson = AILabRepository.encodeLossHistory(mon.lossHistory),
                valLossHistoryJson = AILabRepository.encodeValLossHistory(mon.valLossHistory),
                snapshotsJson = AILabRepository.encodeSnapshots(mon.snapshots),
                status = newStatus.name,
            )
            activeExperimentEntity = repository.saveExperimentWithWeights(updated, model.params)
        }
        monitorState.update {
            it.copy(
                status = newStatus,
                statusBanner = banner,
                lastSavedStep = mon.completedSteps,
            )
        }
    }

    private fun downsampleInPlace(list: MutableList<LossPoint>) {
        // Keep first point, last point, and stride-2 middle points to preserve smooth chart density
        val compacted = ArrayList<LossPoint>(list.size / 2 + 2)
        for (i in list.indices) {
            if (i == 0 || i == list.lastIndex || i % 2 == 0) {
                compacted.add(list[i])
            }
        }
        list.clear()
        list.addAll(compacted)
    }

    private fun downsampleValInPlace(list: MutableList<ValLossPoint>) {
        val compacted = ArrayList<ValLossPoint>(list.size / 2 + 2)
        for (i in list.indices) {
            if (i == 0 || i == list.lastIndex || i % 2 == 0) {
                compacted.add(list[i])
            }
        }
        list.clear()
        list.addAll(compacted)
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) {
                    val name = cursor.getString(idx)
                    if (!name.isNullOrBlank()) return name
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "imported_corpus.txt"
    }

    override fun onCleared() {
        trainingJob?.cancel()
        activeModel?.close()
        super.onCleared()
    }

    companion object {
        fun factory(repository: AILabRepository): ViewModelProvider.Factory {
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return TrainingStudioViewModel(repository) as T
                }
            }
        }
    }
}
