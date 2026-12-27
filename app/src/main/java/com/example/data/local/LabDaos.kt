package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface LessonProgressDao {
    @Query("SELECT * FROM lesson_progress ORDER BY lessonId ASC")
    fun observeAllProgress(): Flow<List<LessonProgressEntity>>

    @Query("SELECT * FROM lesson_progress WHERE lessonId = :lessonId LIMIT 1")
    suspend fun getById(lessonId: String): LessonProgressEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(progress: LessonProgressEntity)
}

@Dao
interface CorpusDao {
    @Query("SELECT * FROM corpora ORDER BY isBuiltIn DESC, createdAt DESC")
    fun observeAllCorpora(): Flow<List<CorpusEntity>>

    @Query("SELECT * FROM corpora WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): CorpusEntity?

    @Query("SELECT COUNT(*) FROM corpora WHERE isBuiltIn = 1")
    suspend fun countBuiltIn(): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAllIgnore(corpora: List<CorpusEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(corpus: CorpusEntity)

    @Query("DELETE FROM corpora WHERE id = :id AND isBuiltIn = 0")
    suspend fun deleteCustomById(id: String)
}

@Dao
interface TrainingExperimentDao {
    @Query("SELECT * FROM training_experiments ORDER BY updatedAt DESC")
    fun observeAllExperiments(): Flow<List<TrainingExperimentEntity>>

    @Query("SELECT * FROM training_experiments WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): TrainingExperimentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(experiment: TrainingExperimentEntity)

    @Query("DELETE FROM training_experiments WHERE id = :id")
    suspend fun deleteById(id: String)
}
