package com.example.ui.vault

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.TrainingExperimentEntity
import com.example.data.model.LossPoint
import com.example.data.model.TrainingStatus
import com.example.data.repository.AILabRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class VaultModelItem(
    val entity: TrainingExperimentEntity,
    val status: TrainingStatus,
    val fileSizeBytes: Long,
    val lossPoints: List<LossPoint>,
    val isCompared: Boolean,
)

data class ModelVaultUiState(
    val items: List<VaultModelItem> = emptyList(),
    val totalStorageBytes: Long = 0L,
    val comparedItems: List<VaultModelItem> = emptyList(),
    val pendingDelete: TrainingExperimentEntity? = null,
    val statusBanner: String? = null,
)

class ModelVaultViewModel(
    private val repository: AILabRepository,
) : ViewModel() {

    private val comparedIds = MutableStateFlow<Set<String>>(emptySet())
    private val storageBytes = MutableStateFlow(0L)
    private val pendingDelete = MutableStateFlow<TrainingExperimentEntity?>(null)
    private val bannerMessage = MutableStateFlow<String?>(null)

    val uiState: StateFlow<ModelVaultUiState> = combine(
        repository.experiments,
        comparedIds,
        storageBytes,
        pendingDelete,
        bannerMessage,
    ) { experiments, compareSet, bytes, toDelete, banner ->
        val existingIds = experiments.map { it.id }.toSet()
        val validCompare = compareSet.intersect(existingIds)

        val mapped = experiments.map { exp ->
            val parsedStatus = runCatching { TrainingStatus.valueOf(exp.status) }
                .getOrDefault(TrainingStatus.PAUSED)
            VaultModelItem(
                entity = exp,
                status = parsedStatus,
                fileSizeBytes = repository.weightFileSizeBytes(exp.weightFilePath),
                lossPoints = AILabRepository.decodeLossHistory(exp.lossHistoryJson),
                isCompared = exp.id in validCompare,
            )
        }

        ModelVaultUiState(
            items = mapped,
            totalStorageBytes = bytes,
            comparedItems = mapped.filter { it.isCompared },
            pendingDelete = toDelete,
            statusBanner = banner,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = ModelVaultUiState(),
    )

    init {
        refreshStorage()
    }

    fun refreshStorage() {
        viewModelScope.launch {
            storageBytes.value = repository.totalWeightStorageBytes()
        }
    }

    fun toggleCompare(experimentId: String) {
        comparedIds.update { current ->
            if (experimentId in current) {
                current - experimentId
            } else if (current.size >= MAX_COMPARE_MODELS) {
                bannerMessage.value = "曲线对比最多同时叠加 $MAX_COMPARE_MODELS 个模型，请先取消一个"
                current
            } else {
                current + experimentId
            }
        }
    }

    fun autoSelectTopTwoForCompare() {
        val topIds = uiState.value.items
            .filter { it.lossPoints.size >= 2 }
            .take(3)
            .map { it.entity.id }
            .toSet()
        comparedIds.value = topIds
    }

    fun clearCompare() {
        comparedIds.value = emptySet()
    }

    fun requestDelete(entity: TrainingExperimentEntity) {
        pendingDelete.value = entity
    }

    fun dismissDelete() {
        pendingDelete.value = null
    }

    fun confirmDelete() {
        val target = pendingDelete.value ?: return
        pendingDelete.value = null
        viewModelScope.launch {
            repository.deleteExperiment(target)
            comparedIds.update { it - target.id }
            storageBytes.value = repository.totalWeightStorageBytes()
            bannerMessage.value = "已删除「${target.name}」及其本地 .bin 权重文件"
        }
    }

    fun dismissBanner() {
        bannerMessage.value = null
    }

    companion object {
        const val MAX_COMPARE_MODELS = 4

        fun factory(repository: AILabRepository): ViewModelProvider.Factory {
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return ModelVaultViewModel(repository) as T
                }
            }
        }
    }
}
