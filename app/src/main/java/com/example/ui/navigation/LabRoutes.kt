package com.example.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderCopy
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.FolderCopy
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.R

object LabRoutes {
    const val LEARN_LAB = "learn_lab"
    const val TRAINING_STUDIO = "training_studio"
    const val MODEL_VAULT = "model_vault"
    const val EXPERIMENT_DETAIL_PATTERN = "experiment/{lessonId}"
    const val INFERENCE_PATTERN = "inference/{experimentId}"

    fun experimentDetail(lessonId: String): String = "experiment/$lessonId"
    fun inference(experimentId: String): String = "inference/$experimentId"
}

enum class LabTopDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
) {
    LEARN(
        route = LabRoutes.LEARN_LAB,
        labelRes = R.string.nav_learn,
        selectedIcon = Icons.Filled.Science,
        unselectedIcon = Icons.Outlined.Science,
        testTag = "nav_tab_learn",
    ),
    STUDIO(
        route = LabRoutes.TRAINING_STUDIO,
        labelRes = R.string.nav_studio,
        selectedIcon = Icons.Filled.Tune,
        unselectedIcon = Icons.Outlined.Tune,
        testTag = "nav_tab_studio",
    ),
    VAULT(
        route = LabRoutes.MODEL_VAULT,
        labelRes = R.string.nav_vault,
        selectedIcon = Icons.Filled.FolderCopy,
        unselectedIcon = Icons.Outlined.FolderCopy,
        testTag = "nav_tab_vault",
    ),
}
