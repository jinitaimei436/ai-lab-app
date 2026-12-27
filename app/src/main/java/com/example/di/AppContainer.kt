package com.example.di

import android.content.Context
import com.example.data.local.AILabDatabase
import com.example.data.local.CorpusStorageManager
import com.example.data.local.WeightStorageManager
import com.example.data.repository.AILabRepository

/**
 * Manual Dependency Injection container scoped to the Application lifecycle.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: AILabDatabase by lazy {
        AILabDatabase.getInstance(appContext)
    }

    val weightStorage: WeightStorageManager by lazy {
        WeightStorageManager(appContext)
    }

    val corpusStorage: CorpusStorageManager by lazy {
        CorpusStorageManager(appContext)
    }

    val repository: AILabRepository by lazy {
        AILabRepository(
            lessonProgressDao = database.lessonProgressDao(),
            corpusDao = database.corpusDao(),
            experimentDao = database.trainingExperimentDao(),
            weightStorage = weightStorage,
            corpusStorage = corpusStorage,
        )
    }
}
