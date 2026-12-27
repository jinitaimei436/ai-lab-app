package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.data.model.LabCurriculum
import com.example.di.AppContainer
import com.example.ui.learn.Exp01TokenizationScreen
import com.example.ui.learn.Exp02EmbeddingScreen
import com.example.ui.learn.Exp03AttentionScreen
import com.example.ui.learn.Exp04LossScreen
import com.example.ui.learn.Exp05GradientScreen
import com.example.ui.learn.Exp06DecodingScreen
import com.example.ui.learn.LearnExperimentViewModel
import com.example.ui.navigation.LabRoutes
import com.example.ui.navigation.LabTopDestination
import com.example.ui.screens.LearnLabOverviewScreen
import com.example.ui.studio.TrainingStudioScreen
import com.example.ui.studio.TrainingStudioViewModel
import com.example.ui.theme.AILabTheme
import com.example.ui.vault.InferenceSandboxScreen
import com.example.ui.vault.InferenceSandboxViewModel
import com.example.ui.vault.ModelVaultScreen
import com.example.ui.vault.ModelVaultViewModel

@Composable
fun AILabApp(
    appContainer: AppContainer,
) {
    val mainViewModel: MainLabViewModel = viewModel(
        factory = MainLabViewModel.factory(appContainer.repository),
    )
    val learnViewModel: LearnExperimentViewModel = viewModel(
        factory = LearnExperimentViewModel.factory(appContainer.repository),
    )
    val studioViewModel: TrainingStudioViewModel = viewModel(
        factory = TrainingStudioViewModel.factory(appContainer.repository),
    )
    val vaultViewModel: ModelVaultViewModel = viewModel(
        factory = ModelVaultViewModel.factory(appContainer.repository),
    )

    val uiState by mainViewModel.uiState.collectAsStateWithLifecycle()
    val studioUiState by studioViewModel.uiState.collectAsStateWithLifecycle()
    val vaultUiState by vaultViewModel.uiState.collectAsStateWithLifecycle()
    val exp01State by learnViewModel.exp01State.collectAsStateWithLifecycle()
    val exp02State by learnViewModel.exp02State.collectAsStateWithLifecycle()
    val exp03State by learnViewModel.exp03State.collectAsStateWithLifecycle()
    val exp04State by learnViewModel.exp04State.collectAsStateWithLifecycle()
    val exp05State by learnViewModel.exp05State.collectAsStateWithLifecycle()
    val exp06State by learnViewModel.exp06State.collectAsStateWithLifecycle()

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: LabRoutes.LEARN_LAB
    val isTopLevelRoute = LabTopDestination.entries.any { it.route == currentRoute }

    // Keep Vault storage stats up to date whenever user switches to Vault or completes checkpoints
    LaunchedEffect(currentRoute, uiState.experiments.size) {
        if (currentRoute == LabRoutes.MODEL_VAULT) {
            mainViewModel.refreshStorageStats()
            vaultViewModel.refreshStorage()
        }
    }

    val navigateToTopDestination: (String) -> Unit = { route ->
        if (currentRoute != route) {
            navController.navigate(route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    val openNextExperiment: (Int) -> Unit = { nextIndex ->
        navController.navigate(LabRoutes.experimentDetail(LabCurriculum.lessons[nextIndex].id)) {
            popUpTo(LabRoutes.LEARN_LAB)
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!useNavRail && isTopLevelRoute) {
                    Box {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 0.dp,
                        ) {
                            LabTopDestination.entries.forEach { dest ->
                                val selected = currentRoute == dest.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateToTopDestination(dest.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = stringResource(dest.labelRes),
                                        )
                                    },
                                    label = { Text(text = stringResource(dest.labelRes)) },
                                    modifier = Modifier.testTag(dest.testTag),
                                )
                            }
                        }
                        HorizontalDivider(
                            color = AILabTheme.labColors.cardBorder,
                            thickness = 1.dp,
                            modifier = Modifier.align(Alignment.TopCenter),
                        )
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useNavRail && isTopLevelRoute) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight(),
                    ) {
                        LabTopDestination.entries.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTopDestination(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes),
                                    )
                                },
                                label = { Text(text = stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag(dest.testTag),
                            )
                        }
                    }
                    VerticalDivider(
                        color = AILabTheme.labColors.cardBorder,
                        thickness = 1.dp,
                    )
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = LabRoutes.LEARN_LAB,
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 840.dp),
                    ) {
                        composable(LabRoutes.LEARN_LAB) {
                            LearnLabOverviewScreen(
                                progressMap = uiState.lessonProgressMap,
                                onOpenExperiment = { lessonId ->
                                    navController.navigate(LabRoutes.experimentDetail(lessonId))
                                },
                                onNavigateToStudio = {
                                    navigateToTopDestination(LabRoutes.TRAINING_STUDIO)
                                },
                            )
                        }
                        composable(
                            route = LabRoutes.EXPERIMENT_DETAIL_PATTERN,
                            arguments = listOf(navArgument("lessonId") { type = NavType.StringType }),
                        ) { entry ->
                            val lessonId = entry.arguments?.getString("lessonId") ?: LabCurriculum.lessons[0].id
                            val isDone = uiState.lessonProgressMap[lessonId]?.completed == true
                            when (lessonId) {
                                LabCurriculum.lessons[0].id -> Exp01TokenizationScreen(
                                    uiState = exp01State,
                                    completed = isDone,
                                    onUpdateText = learnViewModel::updateExp01Text,
                                    onStepBpeOnce = learnViewModel::stepBpeMergeOnce,
                                    onStepBpeFive = { learnViewModel.stepBpeMergeMultiple(5) },
                                    onResetBpe = learnViewModel::resetBpeMerges,
                                    onMarkCompleted = { learnViewModel.markCompleted(lessonId) },
                                    onGoNext = { openNextExperiment(1) },
                                    onBack = { navController.popBackStack() },
                                )
                                LabCurriculum.lessons[1].id -> Exp02EmbeddingScreen(
                                    uiState = exp02State,
                                    completed = isDone,
                                    onSelectWord = learnViewModel::selectSemanticWord,
                                    onSelectPair = learnViewModel::selectSemanticPair,
                                    onSelectOrderPair = learnViewModel::selectOrderPair,
                                    onTogglePE = learnViewModel::togglePositionalEncoding,
                                    onUpdatePeStrength = learnViewModel::updatePeStrength,
                                    onMarkCompleted = { learnViewModel.markCompleted(lessonId) },
                                    onGoNext = { openNextExperiment(2) },
                                    onBack = { navController.popBackStack() },
                                )
                                LabCurriculum.lessons[2].id -> Exp03AttentionScreen(
                                    uiState = exp03State,
                                    completed = isDone,
                                    onSelectPreset = learnViewModel::selectAttentionPreset,
                                    onSelectQuery = learnViewModel::selectAttentionQuery,
                                    onSelectHead = learnViewModel::selectAttentionHead,
                                    onToggleCausalMask = learnViewModel::toggleCausalMask,
                                    onMarkCompleted = { learnViewModel.markCompleted(lessonId) },
                                    onGoNext = { openNextExperiment(3) },
                                    onBack = { navController.popBackStack() },
                                )
                                LabCurriculum.lessons[3].id -> Exp04LossScreen(
                                    uiState = exp04State,
                                    completed = isDone,
                                    onSelectScenario = learnViewModel::selectLossScenario,
                                    onUpdateTemperature = learnViewModel::updateLossTemperature,
                                    onUpdateProbeProbability = learnViewModel::updateLossProbeProbability,
                                    onMarkCompleted = { learnViewModel.markCompleted(lessonId) },
                                    onGoNext = { openNextExperiment(4) },
                                    onBack = { navController.popBackStack() },
                                )
                                LabCurriculum.lessons[4].id -> Exp05GradientScreen(
                                    uiState = exp05State,
                                    completed = isDone,
                                    onUpdateLr = learnViewModel::updateExp05LearningRate,
                                    onStepOnce = learnViewModel::stepGradientOnce,
                                    onToggleAuto = learnViewModel::toggleAutoGradientDescent,
                                    onResetTerrain = learnViewModel::resetGradientTerrain,
                                    onSelectOverfitPhrase = learnViewModel::selectOverfitPhrase,
                                    onRunOverfitDemo = learnViewModel::runMicroOverfitDemo,
                                    onMarkCompleted = { learnViewModel.markCompleted(lessonId) },
                                    onGoNext = { openNextExperiment(5) },
                                    onBack = { navController.popBackStack() },
                                )
                                LabCurriculum.lessons[5].id -> Exp06DecodingScreen(
                                    uiState = exp06State,
                                    completed = isDone,
                                    onSelectPreset = learnViewModel::selectDecodingPreset,
                                    onToggleGreedy = learnViewModel::toggleGreedyMode,
                                    onUpdateTopK = learnViewModel::updateDecodingTopK,
                                    onUpdateTemperature = learnViewModel::updateDecodingTemperature,
                                    onStepOnce = learnViewModel::stepDecodeOnce,
                                    onAutoSix = learnViewModel::autoDecodeSixTokens,
                                    onReset = learnViewModel::resetDecoding,
                                    onMarkCompleted = { learnViewModel.markCompleted(lessonId) },
                                    onGoToStudio = {
                                        navController.popBackStack(LabRoutes.LEARN_LAB, inclusive = false)
                                        navigateToTopDestination(LabRoutes.TRAINING_STUDIO)
                                    },
                                    onBack = { navController.popBackStack() },
                                )
                                else -> {
                                    navController.popBackStack()
                                }
                            }
                        }
                        composable(LabRoutes.TRAINING_STUDIO) {
                            TrainingStudioScreen(
                                uiState = studioUiState,
                                viewModel = studioViewModel,
                                onOpenVault = {
                                    navigateToTopDestination(LabRoutes.MODEL_VAULT)
                                },
                            )
                        }
                        composable(LabRoutes.MODEL_VAULT) {
                            ModelVaultScreen(
                                uiState = vaultUiState,
                                onRefreshStorage = vaultViewModel::refreshStorage,
                                onOpenInference = { experimentId ->
                                    navController.navigate(LabRoutes.inference(experimentId))
                                },
                                onResumeTraining = { experimentId ->
                                    studioViewModel.loadSavedExperimentForResume(experimentId)
                                    navigateToTopDestination(LabRoutes.TRAINING_STUDIO)
                                },
                                onToggleCompare = vaultViewModel::toggleCompare,
                                onAutoCompare = vaultViewModel::autoSelectTopTwoForCompare,
                                onClearCompare = vaultViewModel::clearCompare,
                                onRequestDelete = { item -> vaultViewModel.requestDelete(item.entity) },
                                onConfirmDelete = vaultViewModel::confirmDelete,
                                onDismissDelete = vaultViewModel::dismissDelete,
                                onDismissBanner = vaultViewModel::dismissBanner,
                                onNavigateToStudio = {
                                    navigateToTopDestination(LabRoutes.TRAINING_STUDIO)
                                },
                            )
                        }
                        composable(
                            route = LabRoutes.INFERENCE_PATTERN,
                            arguments = listOf(navArgument("experimentId") { type = NavType.StringType }),
                        ) { entry ->
                            val experimentId = entry.arguments?.getString("experimentId").orEmpty()
                            val inferenceViewModel: InferenceSandboxViewModel = viewModel(
                                key = "inference_$experimentId",
                                factory = InferenceSandboxViewModel.factory(
                                    experimentId = experimentId,
                                    repository = appContainer.repository,
                                ),
                            )
                            val inferenceState by inferenceViewModel.uiState.collectAsStateWithLifecycle()
                            InferenceSandboxScreen(
                                uiState = inferenceState,
                                onUpdatePrompt = inferenceViewModel::updatePrompt,
                                onUpdateTemperature = inferenceViewModel::updateTemperature,
                                onUpdateTopK = inferenceViewModel::updateTopK,
                                onUpdateMaxTokens = inferenceViewModel::updateMaxNewTokens,
                                onGenerate = inferenceViewModel::generateText,
                                onSelectStep = inferenceViewModel::selectStep,
                                onBack = { navController.popBackStack() },
                            )
                        }
                    }
                }
            }
        }
    }
}
