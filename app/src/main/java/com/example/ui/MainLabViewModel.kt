package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.CorpusEntity
import com.example.data.local.LessonProgressEntity
import com.example.data.local.TrainingExperimentEntity
import com.example.data.model.ModelArchitecturePreset
import com.example.data.model.ModelPresets
import com.example.data.model.TransformerParamBreakdown
import com.example.data.repository.AILabRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MainLabUiState(
    val lessonProgressMap: Map<String, LessonProgressEntity> = emptyMap(),
    val corpora: List<CorpusEntity> = emptyList(),
    val experiments: List<TrainingExperimentEntity> = emptyList(),
    val selectedCorpusId: String? = null,
    val selectedPreset: ModelArchitecturePreset = ModelPresets.all.first(),
    val totalWeightStorageBytes: Long = 0L,
) {
    val selectedCorpus: CorpusEntity?
        get() = corpora.firstOrNull { it.id == selectedCorpusId } ?: corpora.firstOrNull()

    val activeParamBreakdown: TransformerParamBreakdown
        get() {
            // Add 4 special tokens (<PAD>, <BOS>, <EOS>, <UNK>) to corpus unique character count
            val vocabSize = ((selectedCorpus?.uniqueCharCount ?: 400) + 4).coerceAtLeast(64)
            return ModelPresets.calculateParamBreakdown(
                vocabSize = vocabSize,
                dModel = selectedPreset.dModel,
                nLayers = selectedPreset.nLayers,
                contextLen = selectedPreset.contextLen,
                dFf = selectedPreset.dFf,
            )
        }

    val completedLessonCount: Int
        get() = lessonProgressMap.values.count { it.completed }
}

class MainLabViewModel(
    private val repository: AILabRepository,
) : ViewModel() {

    private val selectedCorpusId = MutableStateFlow<String?>(null)
    private val selectedPreset = MutableStateFlow(ModelPresets.all.first())
    private val totalStorageBytes = MutableStateFlow(0L)

    val uiState: StateFlow<MainLabUiState> = combine(
        repository.lessonProgress,
        repository.corpora,
        repository.experiments,
        selectedCorpusId,
        selectedPreset,
    ) { progressList, corpora, experiments, corpusId, preset ->
        MainLabUiState(
            lessonProgressMap = progressList.associateBy { it.lessonId },
            corpora = corpora,
            experiments = experiments,
            selectedCorpusId = corpusId ?: corpora.firstOrNull()?.id,
            selectedPreset = preset,
            totalWeightStorageBytes = totalStorageBytes.value,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = MainLabUiState(),
    )

    init {
        viewModelScope.launch {
            repository.ensureSeeded()
            totalStorageBytes.value = repository.totalWeightStorageBytes()
        }
    }

    fun selectCorpus(corpusId: String) {
        selectedCorpusId.value = corpusId
    }

    fun selectPreset(preset: ModelArchitecturePreset) {
        selectedPreset.value = preset
    }

    fun refreshStorageStats() {
        viewModelScope.launch {
            totalStorageBytes.value = repository.totalWeightStorageBytes()
        }
    }

    companion object {
        fun factory(repository: AILabRepository): ViewModelProvider.Factory {
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return MainLabViewModel(repository) as T
                }
            }
        }
    }
}
