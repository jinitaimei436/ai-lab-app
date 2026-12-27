package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        LessonProgressEntity::class,
        CorpusEntity::class,
        TrainingExperimentEntity::class,
    ],
    version = 2,
    exportSchema = false,
)
abstract class AILabDatabase : RoomDatabase() {
    abstract fun lessonProgressDao(): LessonProgressDao
    abstract fun corpusDao(): CorpusDao
    abstract fun trainingExperimentDao(): TrainingExperimentDao

    companion object {
        @Volatile
        private var INSTANCE: AILabDatabase? = null

        fun getInstance(context: Context): AILabDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AILabDatabase::class.java,
                    "ai_lab_offline.db",
                ).fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
