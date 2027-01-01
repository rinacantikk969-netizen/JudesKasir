package com.example.kasir.cloud

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R

@Composable
fun ConnectionStatusBar(
    syncState: CloudSyncState,
    snapshot: CloudSyncSnapshot,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val containerColor = when (syncState) {
        CloudSyncState.SYNCED -> MaterialTheme.colorScheme.tertiaryContainer
        CloudSyncState.SYNCING, CloudSyncState.LOCAL_ONLY -> MaterialTheme.colorScheme.secondaryContainer
        CloudSyncState.OFFLINE, CloudSyncState.ERROR -> MaterialTheme.colorScheme.errorContainer
    }
    val contentColor = when (syncState) {
        CloudSyncState.SYNCED -> MaterialTheme.colorScheme.onTertiaryContainer
        CloudSyncState.SYNCING, CloudSyncState.LOCAL_ONLY -> MaterialTheme.colorScheme.onSecondaryContainer
        CloudSyncState.OFFLINE, CloudSyncState.ERROR -> MaterialTheme.colorScheme.onErrorContainer
    }
    val statusText = when (syncState) {
        CloudSyncState.SYNCED -> stringResource(R.string.conn_strip_synced)
        CloudSyncState.SYNCING -> if (snapshot.pendingWritesCount > 0) {
            stringResource(R.string.conn_strip_syncing_count, snapshot.pendingWritesCount)
        } else {
            stringResource(R.string.conn_strip_syncing)
        }
        CloudSyncState.OFFLINE -> stringResource(R.string.conn_strip_offline)
        CloudSyncState.LOCAL_ONLY -> stringResource(R.string.conn_strip_local)
        CloudSyncState.ERROR -> stringResource(R.string.conn_strip_error)
    }
    val trailingText = when (syncState) {
        CloudSyncState.SYNCED -> CloudSyncStatusResolver.formatLastSyncedLabel(snapshot.lastSyncedAtMs)
        CloudSyncState.LOCAL_ONLY -> stringResource(R.string.conn_strip_connect_cta)
        CloudSyncState.SYNCING -> ""
        CloudSyncState.OFFLINE, CloudSyncState.ERROR -> stringResource(R.string.conn_strip_check_cta)
    }
    val cdText = stringResource(R.string.cd_connection_status)

    Surface(
        color = containerColor,
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = "$statusText. $cdText" }
            .clickable(onClick = onClick)
            .testTag("connection_status_bar")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            when (syncState) {
                CloudSyncState.SYNCING -> CircularProgressIndicator(
                    color = contentColor,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(16.dp)
                )
                CloudSyncState.SYNCED -> Icon(
                    imageVector = Icons.Rounded.CloudDone,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(18.dp)
                )
                CloudSyncState.LOCAL_ONLY -> Icon(
                    imageVector = Icons.Rounded.CloudOff,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(18.dp)
                )
                CloudSyncState.OFFLINE -> Icon(
                    imageVector = Icons.Rounded.WifiOff,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(18.dp)
                )
                CloudSyncState.ERROR -> Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(18.dp)
                )
            }

            Text(
                text = statusText,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            if (trailingText.isNotEmpty()) {
                Text(
                    text = trailingText,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = contentColor,
                    maxLines = 1
                )
            }
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
fun ConnectionStatusDialog(
    syncState: CloudSyncState,
    snapshot: CloudSyncSnapshot,
    isOnline: Boolean,
    cloudUserEmail: String,
    databaseId: String,
    onVerifyServer: () -> Unit,
    onLinkGoogle: () -> Unit,
    onDismiss: () -> Unit
) {
    val firebaseLabel = when (syncState) {
        CloudSyncState.SYNCED -> stringResource(R.string.conn_dialog_firebase_synced)
        CloudSyncState.SYNCING -> stringResource(R.string.conn_dialog_firebase_syncing)
        CloudSyncState.OFFLINE -> stringResource(R.string.conn_dialog_firebase_offline)
        CloudSyncState.LOCAL_ONLY -> stringResource(R.string.conn_dialog_firebase_local)
        CloudSyncState.ERROR -> stringResource(R.string.conn_dialog_firebase_error)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.conn_dialog_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusDetailRow(
                    label = stringResource(R.string.conn_dialog_internet_label),
                    value = stringResource(
                        if (isOnline) R.string.conn_dialog_internet_on else R.string.conn_dialog_internet_off
                    ),
                    isPositive = isOnline,
                    isError = !isOnline
                )
                StatusDetailRow(
                    label = stringResource(R.string.conn_dialog_firebase_label),
                    value = firebaseLabel,
                    isPositive = syncState == CloudSyncState.SYNCED,
                    isError = syncState == CloudSyncState.ERROR || syncState == CloudSyncState.OFFLINE
                )
                if (snapshot.isCloudLinked) {
                    StatusDetailRow(
                        label = stringResource(R.string.conn_dialog_pending_label),
                        value = if (snapshot.pendingWritesCount == 0) {
                            stringResource(R.string.conn_dialog_pending_none)
                        } else {
                            stringResource(R.string.conn_dialog_pending_count, snapshot.pendingWritesCount)
                        },
                        isPositive = snapshot.pendingWritesCount == 0
                    )
                    StatusDetailRow(
                        label = stringResource(R.string.conn_dialog_last_sync_label),
                        value = CloudSyncStatusResolver.formatLastSyncedLabel(snapshot.lastSyncedAtMs)
                    )
                    if (cloudUserEmail.isNotBlank()) {
                        StatusDetailRow(
                            label = stringResource(R.string.conn_dialog_account_label),
                            value = cloudUserEmail
                        )
                    }
                    StatusDetailRow(
                        label = stringResource(R.string.conn_dialog_db_label),
                        value = databaseId
                    )
                    snapshot.lastError?.takeIf { it.isNotBlank() }?.let { err ->
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                } else {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text(
                        text = stringResource(R.string.conn_dialog_local_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            if (snapshot.isCloudLinked) {
                Button(
                    onClick = onVerifyServer,
                    enabled = !snapshot.isChecking,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("conn_dialog_check_button")
                ) {
                    if (snapshot.isChecking) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.conn_dialog_check_btn))
                }
            } else {
                Button(
                    onClick = onLinkGoogle,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("conn_dialog_link_button")
                ) {
                    Text(stringResource(R.string.conn_dialog_link_btn))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.dialog_ok))
            }
        }
    )
}

@Composable
private fun StatusDetailRow(
    label: String,
    value: String,
    isPositive: Boolean = false,
    isError: Boolean = false
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = when {
                isError -> MaterialTheme.colorScheme.error
                isPositive -> MaterialTheme.colorScheme.tertiary
                else -> MaterialTheme.colorScheme.onSurface
            }
        )
    }
}
