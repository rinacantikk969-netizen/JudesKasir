package com.example.kasir.components

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.kasir.ShiftNoteHistoryEntry

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShiftNotesSheet(
    initialNote: String,
    lastUpdatedMeta: String,
    shiftLabel: String,
    activeCashierName: String,
    historyEntries: List<ShiftNoteHistoryEntry>,
    onSaveNote: (String) -> Unit,
    onClearNote: () -> Unit,
    onDeleteHistory: (entryId: String) -> Unit,
    onCopyText: (String) -> Unit,
    onPrintThermal: (String) -> Unit,
    onShareWhatsApp: (String) -> Unit,
    onEmptyAttempt: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val haptics = LocalHapticFeedback.current
    var draftNote by remember(initialNote) { mutableStateOf(initialNote) }
    var showHistoryTab by remember { mutableStateOf(false) }
    var confirmClearActive by remember { mutableStateOf(false) }
    var pendingDeleteEntry by remember { mutableStateOf<ShiftNoteHistoryEntry?>(null) }

    fun formatNotePayload(
        body: String,
        headerShift: String,
        meta: String,
        cashier: String = activeCashierName
    ): String {
        return buildString {
            appendLine("BAKMIE JUDES - SERAH TERIMA SHIFT")
            appendLine(headerShift)
            if (cashier.isNotBlank()) {
                appendLine("Kasir: ${cashier.trim()}")
            }
            if (meta.isNotBlank()) {
                appendLine(meta)
            }
            appendLine("--------------------------------")
            append(body.trim())
        }
    }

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
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.secondaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.EditNote,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.notes_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.notes_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("notes_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.dialog_cancel)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilterChip(
                    selected = !showHistoryTab,
                    onClick = { showHistoryTab = false },
                    label = { Text(stringResource(R.string.notes_tab_write)) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.EditNote,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("notes_tab_write")
                )
                FilterChip(
                    selected = showHistoryTab,
                    onClick = { showHistoryTab = true },
                    label = {
                        Text(
                            text = stringResource(R.string.notes_tab_history, historyEntries.size),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("notes_tab_history")
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (!showHistoryTab) {
                if (lastUpdatedMeta.isNotBlank()) {
                    Text(
                        text = stringResource(R.string.notes_last_updated, lastUpdatedMeta),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier
                            .padding(bottom = 8.dp)
                            .testTag("notes_last_updated_text")
                    )
                }

                OutlinedTextField(
                    value = draftNote,
                    onValueChange = { draftNote = it },
                    placeholder = { Text(stringResource(R.string.notes_hint)) },
                    minLines = 5,
                    maxLines = 10,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("notes_input_field")
                )

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val trimmed = draftNote.trim()
                            if (trimmed.isEmpty()) {
                                onEmptyAttempt()
                            } else {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onPrintThermal(formatNotePayload(trimmed, shiftLabel, lastUpdatedMeta))
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("notes_print_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Print,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.notes_print),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            val trimmed = draftNote.trim()
                            if (trimmed.isEmpty()) {
                                onEmptyAttempt()
                            } else {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onShareWhatsApp(formatNotePayload(trimmed, shiftLabel, lastUpdatedMeta))
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("notes_whatsapp_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.notes_send_wa),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Button(
                    onClick = {
                        val trimmed = draftNote.trim()
                        if (trimmed.isEmpty()) {
                            onEmptyAttempt()
                        } else {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSaveNote(trimmed)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("notes_save_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Save,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.notes_save),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (draftNote.isNotEmpty() || lastUpdatedMeta.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.CenterEnd
                    ) {
                        TextButton(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                confirmClearActive = true
                            },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("notes_clear_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteSweep,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.notes_clear))
                        }
                    }
                }
            } else {
                if (historyEntries.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = stringResource(R.string.notes_history_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .padding(20.dp)
                                .testTag("notes_history_empty")
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        historyEntries.forEach { entry ->
                            val payload = formatNotePayload(
                                body = entry.noteText,
                                headerShift = entry.shiftLabel,
                                meta = entry.dateTimeLabel,
                                cashier = entry.cashierName
                            )
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("notes_history_card_${entry.id}")
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 6.dp)
                                ) {
                                    val header = buildString {
                                        append(entry.shiftLabel)
                                        append(" · ")
                                        append(entry.dateTimeLabel)
                                        if (entry.cashierName.isNotBlank()) {
                                            append(" · ")
                                            append(entry.cashierName)
                                        }
                                    }
                                    Text(
                                        text = header,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = entry.noteText,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        IconButton(
                                            onClick = {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onCopyText(payload)
                                            },
                                            modifier = Modifier.testTag("notes_history_copy_${entry.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.ContentCopy,
                                                contentDescription = stringResource(R.string.recap_copy),
                                                modifier = Modifier.size(19.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onShareWhatsApp(payload)
                                            },
                                            modifier = Modifier.testTag("notes_history_wa_${entry.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Share,
                                                contentDescription = stringResource(R.string.notes_send_wa),
                                                tint = MaterialTheme.colorScheme.tertiary,
                                                modifier = Modifier.size(19.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onPrintThermal(payload)
                                            },
                                            modifier = Modifier.testTag("notes_history_print_${entry.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Print,
                                                contentDescription = stringResource(R.string.notes_print),
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(19.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                pendingDeleteEntry = entry
                                            },
                                            modifier = Modifier.testTag("notes_history_delete_${entry.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.DeleteOutline,
                                                contentDescription = stringResource(R.string.notes_delete_entry),
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(19.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmClearActive) {
        KasirConfirmDialog(
            title = stringResource(R.string.confirm_clear_note_title),
            message = stringResource(R.string.confirm_clear_note_msg),
            confirmLabel = stringResource(R.string.confirm_delete_button),
            onConfirm = {
                confirmClearActive = false
                draftNote = ""
                onClearNote()
            },
            onDismiss = { confirmClearActive = false }
        )
    }

    pendingDeleteEntry?.let { entry ->
        KasirConfirmDialog(
            title = stringResource(R.string.confirm_delete_note_history_title),
            message = stringResource(
                R.string.confirm_delete_note_history_msg,
                "${entry.shiftLabel} (${entry.dateTimeLabel})"
            ),
            confirmLabel = stringResource(R.string.confirm_delete_button),
            onConfirm = {
                pendingDeleteEntry = null
                onDeleteHistory(entry.id)
            },
            onDismiss = { pendingDeleteEntry = null }
        )
    }
}
