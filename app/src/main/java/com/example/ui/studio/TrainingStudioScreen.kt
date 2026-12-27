package com.example.ui.studio

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.TrainingStatus
import com.example.ui.components.LabTagChip
import com.example.ui.theme.AILabTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrainingStudioScreen(
    uiState: TrainingStudioUiState,
    viewModel: TrainingStudioViewModel,
    onOpenVault: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val labColors = AILabTheme.labColors
    val isTraining = uiState.monitor.status == TrainingStatus.TRAINING

    Column(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "1M–2M 动手训练工坊",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "模块化多语料混合 · 手机本地多核从零训练",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (isTraining) {
                    LabTagChip(
                        text = "训练中 S${uiState.monitor.completedSteps}",
                        containerColor = labColors.warningContainer,
                        contentColor = labColors.chartAccent,
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            SingleChoiceSegmentedButtonRow(
                modifier = Modifier.fillMaxWidth(),
            ) {
                StudioTab.entries.forEachIndexed { idx, tab ->
                    SegmentedButton(
                        selected = uiState.activeTab == tab,
                        onClick = { viewModel.switchTab(tab) },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = idx,
                            count = StudioTab.entries.size,
                        ),
                        modifier = Modifier.testTag("studio_tab_${tab.name}"),
                    ) {
                        Text(text = tab.label)
                    }
                }
            }
        }

        when (uiState.activeTab) {
            StudioTab.CONFIGURE -> StudioConfigPanel(
                uiState = uiState,
                viewModel = viewModel,
                modifier = Modifier.weight(1f),
            )
            StudioTab.MONITOR -> StudioMonitorPanel(
                monitor = uiState.monitor,
                keepScreenOn = uiState.config.keepScreenOn,
                onPause = viewModel::pauseTraining,
                onResume = viewModel::resumeActiveTraining,
                onStopAndSave = viewModel::stopAndSaveTraining,
                onGoConfigure = { viewModel.switchTab(StudioTab.CONFIGURE) },
                onOpenVault = onOpenVault,
                modifier = Modifier.weight(1f),
            )
        }
    }
}
