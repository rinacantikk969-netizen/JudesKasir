package com.example.kasir.components

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R

private enum class GuideActionType {
    NONE,
    OPEN_DOWNLOADS,
    OPEN_INSTALL_SETTINGS,
    OPEN_PRINTER_SETTINGS
}

private data class InstallGuideStep(
    val number: Int,
    @param:StringRes val titleRes: Int,
    @param:StringRes val descRes: Int,
    @param:StringRes val tipRes: Int,
    val icon: ImageVector,
    @param:StringRes val actionLabelRes: Int? = null,
    val actionType: GuideActionType = GuideActionType.NONE
)

private val INSTALL_GUIDE_STEPS = listOf(
    InstallGuideStep(
        number = 1,
        titleRes = R.string.guide_step1_title,
        descRes = R.string.guide_step1_desc,
        tipRes = R.string.guide_step1_tip,
        icon = Icons.Rounded.Download,
        actionLabelRes = R.string.guide_step1_action,
        actionType = GuideActionType.OPEN_DOWNLOADS
    ),
    InstallGuideStep(
        number = 2,
        titleRes = R.string.guide_step2_title,
        descRes = R.string.guide_step2_desc,
        tipRes = R.string.guide_step2_tip,
        icon = Icons.Rounded.FolderOpen
    ),
    InstallGuideStep(
        number = 3,
        titleRes = R.string.guide_step3_title,
        descRes = R.string.guide_step3_desc,
        tipRes = R.string.guide_step3_tip,
        icon = Icons.Rounded.Security,
        actionLabelRes = R.string.guide_step3_action,
        actionType = GuideActionType.OPEN_INSTALL_SETTINGS
    ),
    InstallGuideStep(
        number = 4,
        titleRes = R.string.guide_step4_title,
        descRes = R.string.guide_step4_desc,
        tipRes = R.string.guide_step4_tip,
        icon = Icons.Rounded.InstallMobile
    ),
    InstallGuideStep(
        number = 5,
        titleRes = R.string.guide_step5_title,
        descRes = R.string.guide_step5_desc,
        tipRes = R.string.guide_step5_tip,
        icon = Icons.Rounded.Print,
        actionLabelRes = R.string.guide_step5_action,
        actionType = GuideActionType.OPEN_PRINTER_SETTINGS
    )
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InstallGuideSheet(
    completedSteps: Set<Int>,
    onToggleStepDone: (Int) -> Unit,
    onResetGuide: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenInstallSettings: () -> Unit,
    onOpenPrinterSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var currentIndex by remember {
        val firstIncomplete = INSTALL_GUIDE_STEPS.indexOfFirst { it.number !in completedSteps }
        mutableIntStateOf(if (firstIncomplete >= 0) firstIncomplete else 0)
    }

    val totalSteps = INSTALL_GUIDE_STEPS.size
    val currentStep = INSTALL_GUIDE_STEPS[currentIndex]
    val isStepDone = currentStep.number in completedSteps
    val allDone = completedSteps.size >= totalSteps
    val progressFraction = completedSteps.size.toFloat() / totalSteps.toFloat()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.InstallMobile,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.guide_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.guide_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("guide_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.dialog_cancel)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Progress summary & reset button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(
                        R.string.guide_progress_label,
                        currentStep.number,
                        totalSteps,
                        completedSteps.size
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                if (completedSteps.isNotEmpty()) {
                    TextButton(
                        onClick = {
                            onResetGuide()
                            currentIndex = 0
                        },
                        modifier = Modifier.testTag("guide_reset_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.guide_reset))
                    }
                }
            }

            LinearProgressIndicator(
                progress = { progressFraction.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape),
                color = if (allDone) MaterialTheme.colorScheme.tertiary
                else MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Clickable step indicator circles (1-5)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                INSTALL_GUIDE_STEPS.forEachIndexed { idx, step ->
                    val active = idx == currentIndex
                    val done = step.number in completedSteps
                    val bgColor = when {
                        done -> MaterialTheme.colorScheme.tertiary
                        active -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.surfaceContainerHigh
                    }
                    val fgColor = when {
                        done || active -> Color.White
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }

                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(bgColor)
                            .border(
                                width = if (active && !done) 2.dp else 0.dp,
                                color = if (active && !done) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else Color.Transparent,
                                shape = CircleShape
                            )
                            .clickable { currentIndex = idx }
                            .testTag("guide_step_tab_${step.number}"),
                        contentAlignment = Alignment.Center
                    ) {
                        if (done) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = fgColor,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Text(
                                text = step.number.toString(),
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.Bold
                                ),
                                color = fgColor
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Completion celebration banner when all steps are ticked
            if (allDone) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp)
                        .testTag("guide_all_done_banner"),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.TaskAlt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.size(28.dp)
                        )
                        Column {
                            Text(
                                text = stringResource(R.string.guide_all_done_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            Text(
                                text = stringResource(R.string.guide_all_done_desc),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                    }
                }
            }

            // Animated current step card
            AnimatedContent(
                targetState = currentStep,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "install_guide_step"
            ) { step ->
                val stepDone = step.number in completedSteps
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = if (stepDone) {
                        androidx.compose.foundation.BorderStroke(
                            1.5.dp,
                            MaterialTheme.colorScheme.tertiary
                        )
                    } else null
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (stepDone) MaterialTheme.colorScheme.tertiary
                                        else MaterialTheme.colorScheme.primary
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (stepDone) Icons.Rounded.CheckCircle else step.icon,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Text(
                                text = stringResource(step.titleRes),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Text(
                            text = stringResource(step.descRes),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        // Helpful tip pill
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Lightbulb,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = stringResource(step.tipRes),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }

                        // Optional direct shortcut button into Android settings / downloads / printer
                        if (step.actionLabelRes != null && step.actionType != GuideActionType.NONE) {
                            Spacer(modifier = Modifier.height(12.dp))
                            OutlinedButton(
                                onClick = {
                                    when (step.actionType) {
                                        GuideActionType.OPEN_DOWNLOADS -> onOpenDownloads()
                                        GuideActionType.OPEN_INSTALL_SETTINGS -> onOpenInstallSettings()
                                        GuideActionType.OPEN_PRINTER_SETTINGS -> onOpenPrinterSettings()
                                        GuideActionType.NONE -> Unit
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("guide_step_action_${step.number}"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(stringResource(step.actionLabelRes))
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Interactive completion checkbox row
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (stepDone) {
                                MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLowest
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onToggleStepDone(step.number) }
                                .testTag("guide_toggle_done_${step.number}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = stepDone,
                                    onCheckedChange = { onToggleStepDone(step.number) },
                                    colors = CheckboxDefaults.colors(
                                        checkedColor = MaterialTheme.colorScheme.tertiary
                                    )
                                )
                                Text(
                                    text = stringResource(
                                        if (stepDone) R.string.guide_marked_done
                                        else R.string.guide_mark_done
                                    ),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (stepDone) {
                                        MaterialTheme.colorScheme.onTertiaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Prev / Next navigation row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { if (currentIndex > 0) currentIndex -= 1 },
                    enabled = currentIndex > 0,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("guide_prev_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.guide_prev))
                }

                Button(
                    onClick = {
                        if (!isStepDone) {
                            onToggleStepDone(currentStep.number)
                        }
                        if (currentIndex < totalSteps - 1) {
                            currentIndex += 1
                        } else {
                            onDismiss()
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("guide_next_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (currentIndex == totalSteps - 1) {
                            MaterialTheme.colorScheme.tertiary
                        } else {
                            MaterialTheme.colorScheme.primary
                        }
                    ),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(
                        text = stringResource(
                            if (currentIndex == totalSteps - 1) R.string.guide_finish
                            else R.string.guide_next
                        )
                    )
                    if (currentIndex < totalSteps - 1) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}
