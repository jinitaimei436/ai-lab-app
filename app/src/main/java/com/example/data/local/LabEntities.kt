package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "lesson_progress")
data class LessonProgressEntity(
    @PrimaryKey val lessonId: String,
    val completed: Boolean = false,
    val interactionCount: Int = 0,
    val lastUpdatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "corpora")
data class CorpusEntity(
    @PrimaryKey val id: String,
    val title: String,
    val category: String,
    val description: String,
    /** Inline text for small built-in corpora or 2400-char preview for large file-backed imports. */
    val content: String,
    /** Optional absolute path inside filesDir/corpora/ for large multi-million-char imported files. */
    val filePath: String = "",
    val charCount: Int,
    val uniqueCharCount: Int,
    val isBuiltIn: Boolean,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "training_experiments")
data class TrainingExperimentEntity(
    @PrimaryKey val id: String,
    val name: String,
    val corpusId: String,
    val corpusTitle: String,
    val corpusMixSummary: String = "",
    val vocabSize: Int,
    val dModel: Int,
    val nLayers: Int,
    val nHeads: Int,
    val contextLen: Int,
    val totalParams: Long,
    val learningRate: Float,
    val targetSteps: Int,
    val completedSteps: Int,
    val currentLoss: Float,
    val bestLoss: Float,
    val currentValLoss: Float = 0f,
    val lossHistoryJson: String,
    val valLossHistoryJson: String = "",
    val snapshotsJson: String,
    val vocabJson: String,
    val weightFilePath: String,
    val status: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)
