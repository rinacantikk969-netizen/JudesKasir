package com.example.kasir.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R

@Composable
fun NetworkStatusBanner(
    isOnline: Boolean,
    showReconnectedBanner: Boolean,
    pendingSyncCount: Int = 0,
    onOpenLocalTransactions: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val showPendingHint = isOnline && !showReconnectedBanner && pendingSyncCount > 0
    val visible = !isOnline || showReconnectedBanner || showPendingHint
    val backgroundColor = when {
        !isOnline -> MaterialTheme.colorScheme.error
        showReconnectedBanner -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.secondaryContainer
    }
    val contentTint = if (!isOnline || showReconnectedBanner) {
        Color.White
    } else {
        MaterialTheme.colorScheme.onSecondaryContainer
    }
    val icon = when {
        !isOnline -> Icons.Rounded.WifiOff
        showReconnectedBanner -> Icons.Rounded.Wifi
        else -> Icons.Rounded.CloudQueue
    }
    val text = when {
        !isOnline -> stringResource(R.string.banner_offline)
        showReconnectedBanner -> stringResource(R.string.banner_reconnected)
        else -> stringResource(R.string.banner_pending_sync_hint, pendingSyncCount)
    }

    AnimatedVisibility(
        visible = visible,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(backgroundColor)
                .padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp)
                .testTag(
                    when {
                        !isOnline -> "banner_offline"
                        showReconnectedBanner -> "banner_reconnected"
                        else -> "banner_pending_sync"
                    }
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentTint,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = contentTint,
                modifier = Modifier.weight(1f)
            )
            if (!isOnline || showPendingHint) {
                Spacer(modifier = Modifier.width(4.dp))
                TextButton(
                    onClick = onOpenLocalTransactions,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("banner_open_local_tx_btn")
                ) {
                    Text(
                        text = stringResource(R.string.banner_open_local_tx),
                        color = contentTint,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }
    }
}
