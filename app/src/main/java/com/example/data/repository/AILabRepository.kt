package com.example.data.repository

import com.example.data.local.BuiltInCorpora
import com.example.data.local.CorpusDao
import com.example.data.local.CorpusEntity
import com.example.data.local.CorpusStorageManager
import com.example.data.local.LessonProgressDao
import com.example.data.local.LessonProgressEntity
import com.example.data.local.TrainingExperimentDao
import com.example.data.local.TrainingExperimentEntity
import com.example.data.local.WeightStorageManager
import com.example.data.model.LossPoint
import com.example.data.model.TrainingSnapshot
import com.example.data.model.ValLossPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream
import java.util.UUID

class AILabRepository(
    private val lessonProgressDao: LessonProgressDao,
    private val corpusDao: CorpusDao,
    private val experimentDao: TrainingExperimentDao,
    private val weightStorage: WeightStorageManager,
    private val corpusStorage: CorpusStorageManager,
) {
    val lessonProgress: Flow<List<LessonProgressEntity>> = lessonProgressDao.observeAllProgress()
    val corpora: Flow<List<CorpusEntity>> = corpusDao.observeAllCorpora()
    val experiments: Flow<List<TrainingExperimentEntity>> = experimentDao.observeAllExperiments()

    suspend fun ensureSeeded() = withContext(Dispatchers.IO) {
        if (corpusDao.countBuiltIn() < BuiltInCorpora.all().size) {
            corpusDao.insertAllIgnore(BuiltInCorpora.all())
        }
    }

    suspend fun markLessonCompleted(lessonId: String) = withContext(Dispatchers.IO) {
        val existing = lessonProgressDao.getById(lessonId)
        lessonProgressDao.upsert(
            LessonProgressEntity(
                lessonId = lessonId,
                completed = true,
                interactionCount = (existing?.interactionCount ?: 0) + 1,
                lastUpdatedAt = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun recordLessonInteraction(lessonId: String) = withContext(Dispatchers.IO) {
        val existing = lessonProgressDao.getById(lessonId)
        lessonProgressDao.upsert(
            LessonProgressEntity(
                lessonId = lessonId,
                completed = existing?.completed ?: false,
                interactionCount = (existing?.interactionCount ?: 0) + 1,
                lastUpdatedAt = System.currentTimeMillis(),
            ),
        )
    }

    /**
     * Imports a user-selected local training corpus file (.txt, .jsonl, .md, .csv) via streaming
     * into app-private file storage so multi-million-char corpora never overflow SQLite row limits.
     */
    suspend fun importCorpusFromStream(
        fileName: String,
        inputStream: InputStream,
    ): CorpusEntity = withContext(Dispatchers.IO) {
        val id = "import_${UUID.randomUUID().toString().take(8)}"
        val cleanTitle = fileName
            .substringBeforeLast('.')
            .trim()
            .ifBlank { "导入语料" }
            .take(36)

        val stats = corpusStorage.importStream(
            corpusId = id,
            inputStream = inputStream,
            fileName = fileName,
        )

        val entity = CorpusEntity(
            id = id,
            title = cleanTitle,
            category = stats.detectedFormat,
            description = "外部导入的本地训练语料文件（${fileName.take(28)}）",
            content = stats.previewContent,
            filePath = stats.filePath,
            charCount = stats.charCount,
            uniqueCharCount = stats.uniqueCharCount,
            isBuiltIn = false,
            createdAt = System.currentTimeMillis(),
        )
        corpusDao.upsert(entity)
        entity
    }

    suspend fun addPastedCorpus(
        title: String,
        content: String,
        category: String = "粘贴语料",
        description: String = "手动粘贴创建的本地中文训练语料模块",
    ): CorpusEntity = withContext(Dispatchers.IO) {
        val cleaned = content.trim()
        val id = "paste_${UUID.randomUUID().toString().take(8)}"
        // Store large pasted texts on disk too so Room rows stay fast and lightweight
        val useFile = cleaned.length > CorpusStorageManager.PREVIEW_LIMIT
        val path = if (useFile) corpusStorage.saveRawText(id, cleaned) else ""
        val inlinePreview = if (useFile) cleaned.take(CorpusStorageManager.PREVIEW_LIMIT) else cleaned

        val entity = CorpusEntity(
            id = id,
            title = title.trim().ifBlank { "自定义语料" }.take(36),
            category = category,
            description = description,
            content = inlinePreview,
            filePath = path,
            charCount = cleaned.length,
            uniqueCharCount = cleaned.toSet().size,
            isBuiltIn = false,
            createdAt = System.currentTimeMillis(),
        )
        corpusDao.upsert(entity)
        entity
    }

    suspend fun deleteCustomCorpus(corpus: CorpusEntity) = withContext(Dispatchers.IO) {
        if (!corpus.isBuiltIn) {
            corpusStorage.deleteCorpusFile(corpus.filePath)
            corpusDao.deleteCustomById(corpus.id)
        }
    }

    suspend fun readFullCorpusText(corpus: CorpusEntity): String = withContext(Dispatchers.IO) {
        corpusStorage.readFullText(corpus)
    }

    fun streamCorpusLines(corpus: CorpusEntity, consumer: (String) -> Unit) {
        corpusStorage.forEachLine(corpus, consumer)
    }

    suspend fun getCorpusById(id: String): CorpusEntity? = withContext(Dispatchers.IO) {
        corpusDao.getById(id)
    }

    suspend fun saveExperimentWithWeights(
        experiment: TrainingExperimentEntity,
        weights: FloatArray?,
    ): TrainingExperimentEntity = withContext(Dispatchers.IO) {
        val savedPath = if (weights != null) {
            weightStorage.saveWeights(experiment.id, weights)
        } else {
            experiment.weightFilePath
        }
        val updated = experiment.copy(
            weightFilePath = savedPath,
            updatedAt = System.currentTimeMillis(),
        )
        experimentDao.upsert(updated)
        updated
    }

    suspend fun getExperimentById(id: String): TrainingExperimentEntity? = withContext(Dispatchers.IO) {
        experimentDao.getById(id)
    }

    suspend fun loadWeights(filePath: String): FloatArray? = withContext(Dispatchers.IO) {
        weightStorage.loadWeights(filePath)
    }

    suspend fun deleteExperiment(experiment: TrainingExperimentEntity) = withContext(Dispatchers.IO) {
        weightStorage.deleteWeights(experiment.weightFilePath)
        experimentDao.deleteById(experiment.id)
    }

    suspend fun totalWeightStorageBytes(): Long = withContext(Dispatchers.IO) {
        weightStorage.totalStorageBytes()
    }

    fun weightFileSizeBytes(filePath: String): Long = weightStorage.fileSizeBytes(filePath)

    companion object {
        fun encodeLossHistory(points: List<LossPoint>): String {
            val arr = JSONArray()
            for (p in points) {
                val obj = JSONObject()
                obj.put("s", p.step)
                obj.put("l", p.loss.toDouble())
                obj.put("m", p.smoothedLoss.toDouble())
                arr.put(obj)
            }
            return arr.toString()
        }

        fun decodeLossHistory(json: String): List<LossPoint> {
            if (json.isBlank()) return emptyList()
            return runCatching {
                val arr = JSONArray(json)
                List(arr.length()) { idx ->
                    val obj = arr.getJSONObject(idx)
                    LossPoint(
                        step = obj.optInt("s", idx + 1),
                        loss = obj.optDouble("l", 0.0).toFloat(),
                        smoothedLoss = obj.optDouble("m", 0.0).toFloat(),
                    )
                }
            }.getOrDefault(emptyList())
        }

        fun encodeValLossHistory(points: List<ValLossPoint>): String {
            val arr = JSONArray()
            for (p in points) {
                val obj = JSONObject()
                obj.put("s", p.step)
                obj.put("v", p.valLoss.toDouble())
                arr.put(obj)
            }
            return arr.toString()
        }

        fun decodeValLossHistory(json: String): List<ValLossPoint> {
            if (json.isBlank()) return emptyList()
            return runCatching {
                val arr = JSONArray(json)
                List(arr.length()) { idx ->
                    val obj = arr.getJSONObject(idx)
                    ValLossPoint(
                        step = obj.optInt("s", idx + 1),
                        valLoss = obj.optDouble("v", 0.0).toFloat(),
                    )
                }
            }.getOrDefault(emptyList())
        }

        fun encodeSnapshots(snapshots: List<TrainingSnapshot>): String {
            val arr = JSONArray()
            for (snap in snapshots) {
                val obj = JSONObject()
                obj.put("s", snap.step)
                obj.put("l", snap.loss.toDouble())
                obj.put("t", snap.sampleText)
                arr.put(obj)
            }
            return arr.toString()
        }

        fun decodeSnapshots(json: String): List<TrainingSnapshot> {
            if (json.isBlank()) return emptyList()
            return runCatching {
                val arr = JSONArray(json)
                List(arr.length()) { idx ->
                    val obj = arr.getJSONObject(idx)
                    TrainingSnapshot(
                        step = obj.optInt("s", 0),
                        loss = obj.optDouble("l", 0.0).toFloat(),
                        sampleText = obj.optString("t", ""),
                    )
                }
            }.getOrDefault(emptyList())
        }
    }
}
