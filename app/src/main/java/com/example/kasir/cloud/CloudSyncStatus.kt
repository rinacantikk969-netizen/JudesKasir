package com.example.kasir.cloud

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class CloudSyncState {
    LOCAL_ONLY,
    OFFLINE,
    SYNCING,
    SYNCED,
    ERROR
}

data class CloudSyncSnapshot(
    val isCloudLinked: Boolean = false,
    val pendingWritesCount: Int = 0,
    val isFromCache: Boolean = true,
    val hasServerAck: Boolean = false,
    val lastSyncedAtMs: Long? = null,
    val lastError: String? = null,
    val isChecking: Boolean = false
)

object CloudSyncStatusResolver {
    fun resolve(snapshot: CloudSyncSnapshot, isOnline: Boolean): CloudSyncState {
        if (!snapshot.isCloudLinked) return CloudSyncState.LOCAL_ONLY
        if (!isOnline) return CloudSyncState.OFFLINE
        if (snapshot.pendingWritesCount > 0 || snapshot.isChecking) return CloudSyncState.SYNCING
        if (!snapshot.lastError.isNullOrBlank()) return CloudSyncState.ERROR
        if (snapshot.hasServerAck && !snapshot.isFromCache) return CloudSyncState.SYNCED
        return CloudSyncState.SYNCING
    }

    fun formatLastSyncedLabel(
        lastSyncedAtMs: Long?,
        nowMs: Long = System.currentTimeMillis()
    ): String {
        if (lastSyncedAtMs == null || lastSyncedAtMs <= 0L) return "Belum ada"
        val diffSec = ((nowMs - lastSyncedAtMs).coerceAtLeast(0L)) / 1000L
        return when {
            diffSec < 45L -> "Baru saja"
            diffSec < 3600L -> "${diffSec / 60L} mnt lalu"
            else -> SimpleDateFormat("HH:mm", Locale.forLanguageTag("id-ID")).format(Date(lastSyncedAtMs))
        }
    }
}
