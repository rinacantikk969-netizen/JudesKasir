package com.example.kasir.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.kasir.ShiftScheduleConfig
import com.example.kasir.ShiftScheduleHelper
import com.example.kasir.ShiftSlot

@Composable
fun ShiftScheduleDialog(
    currentConfig: ShiftScheduleConfig,
    onSave: (ShiftScheduleConfig) -> Unit,
    onDismiss: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    var useThirdShift by remember(currentConfig) { mutableStateOf(currentConfig.useThirdShift) }
    var s1Label by remember(currentConfig) { mutableStateOf(currentConfig.slot1.label) }
    var s1Hour by remember(currentConfig) { mutableIntStateOf(currentConfig.slot1.startHour) }
    var s2Label by remember(currentConfig) { mutableStateOf(currentConfig.slot2.label) }
    var s2Hour by remember(currentConfig) { mutableIntStateOf(currentConfig.slot2.startHour) }
    var s3Label by remember(currentConfig) { mutableStateOf(currentConfig.slot3.label) }
    var s3Hour by remember(currentConfig) { mutableIntStateOf(currentConfig.slot3.startHour) }

    val activeHours = if (useThirdShift) listOf(s1Hour, s2Hour, s3Hour) else listOf(s1Hour, s2Hour)
    val hasDuplicateHour = activeHours.distinct().size != activeHours.size

    val previewConfig = ShiftScheduleConfig(
        slot1 = ShiftSlot(s1Label.ifBlank { "Shift 1" }, s1Hour),
        slot2 = ShiftSlot(s2Label.ifBlank { "Shift 2" }, s2Hour),
        slot3 = ShiftSlot(s3Label.ifBlank { "Shift 3" }, s3Hour),
        useThirdShift = useThirdShift
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(
                    text = stringResource(R.string.shift_schedule_title),
                    style = MaterialTheme.typography.titleLarge
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.shift_schedule_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.shift_use_third),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Switch(
                        checked = useThirdShift,
                        onCheckedChange = { useThirdShift = it },
                        modifier = Modifier.testTag("shift_use_third_switch")
                    )
                }

                ShiftSlotEditorCard(
                    slotIndex = 1,
                    label = s1Label,
                    startHour = s1Hour,
                    rangeText = if (!hasDuplicateHour) {
                        ShiftScheduleHelper.formatShiftRange(previewConfig.slot1, previewConfig)
                    } else "",
                    onLabelChange = { s1Label = it.take(24) },
                    onHourChange = { s1Hour = ((it % 24) + 24) % 24 }
                )

                ShiftSlotEditorCard(
                    slotIndex = 2,
                    label = s2Label,
                    startHour = s2Hour,
                    rangeText = if (!hasDuplicateHour) {
                        ShiftScheduleHelper.formatShiftRange(previewConfig.slot2, previewConfig)
                    } else "",
                    onLabelChange = { s2Label = it.take(24) },
                    onHourChange = { s2Hour = ((it % 24) + 24) % 24 }
                )

                if (useThirdShift) {
                    ShiftSlotEditorCard(
                        slotIndex = 3,
                        label = s3Label,
                        startHour = s3Hour,
                        rangeText = if (!hasDuplicateHour) {
                            ShiftScheduleHelper.formatShiftRange(previewConfig.slot3, previewConfig)
                        } else "",
                        onLabelChange = { s3Label = it.take(24) },
                        onHourChange = { s3Hour = ((it % 24) + 24) % 24 }
                    )
                }

                if (hasDuplicateHour) {
                    Text(
                        text = stringResource(R.string.shift_duplicate_hour_error),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                TextButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        val def = ShiftScheduleConfig()
                        useThirdShift = def.useThirdShift
                        s1Label = def.slot1.label
                        s1Hour = def.slot1.startHour
                        s2Label = def.slot2.label
                        s2Hour = def.slot2.startHour
                        s3Label = def.slot3.label
                        s3Hour = def.slot3.startHour
                    },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("shift_reset_default_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Restore,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.shift_reset_default))
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSave(previewConfig)
                },
                enabled = !hasDuplicateHour,
                modifier = Modifier.testTag("shift_save_button")
            ) {
                Text(stringResource(R.string.shift_save_action))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("shift_cancel_button")
            ) {
                Text(stringResource(R.string.dialog_cancel))
            }
        }
    )
}

@Composable
private fun ShiftSlotEditorCard(
    slotIndex: Int,
    label: String,
    startHour: Int,
    rangeText: String,
    onLabelChange: (String) -> Unit,
    onHourChange: (Int) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedTextField(
                value = label,
                onValueChange = onLabelChange,
                label = { Text(stringResource(R.string.shift_slot_label, slotIndex)) },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("shift_label_input_$slotIndex")
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.shift_start_hour_label, startHour),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (rangeText.isNotEmpty()) {
                        Text(
                            text = rangeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { onHourChange(startHour - 1) },
                        modifier = Modifier.testTag("shift_hour_minus_$slotIndex")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Remove,
                            contentDescription = "Kurangi jam",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Text(
                        text = startHour.toString().padStart(2, '0'),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                    IconButton(
                        onClick = { onHourChange(startHour + 1) },
                        modifier = Modifier.testTag("shift_hour_plus_$slotIndex")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Tambah jam",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}
