package com.example.kasir

import android.app.Application
import android.content.Context
import android.webkit.JsResult
import androidx.lifecycle.AndroidViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

sealed interface WebLoadState {
    data object Loading : WebLoadState
    data object Ready : WebLoadState
    data class Error(val description: String?) : WebLoadState
}

sealed interface JsDialogState {
    data class Alert(
        val message: String,
        val result: JsResult
    ) : JsDialogState

    data class Confirm(
        val message: String,
        val result: JsResult
    ) : JsDialogState
}

data class KasirUiState(
    val currentUrl: String = KasirConfig.KASIR_URL,
    val pageTitle: String = "",
    val progress: Int = 0,
    val isLoading: Boolean = true,
    val hasFinishedInitialLoad: Boolean = false,
    val canGoBack: Boolean = false,
    val isFullscreen: Boolean = false,
    val keepScreenOn: Boolean = true,
    val webViewGeneration: Int = 0,
    val useSoftwareLayer: Boolean = false,
    val rendererCrashCount: Int = 0,
    val loadState: WebLoadState = WebLoadState.Loading,
    val jsDialog: JsDialogState? = null
)

class KasirViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = application.getSharedPreferences(KasirConfig.PREFS_NAME, Context.MODE_PRIVATE)

    private val _uiState = MutableStateFlow(
        KasirUiState(
            isFullscreen = prefs.getBoolean(KasirConfig.KEY_FULLSCREEN, false),
            keepScreenOn = prefs.getBoolean(KasirConfig.KEY_KEEP_SCREEN_ON, true)
        )
    )
    val uiState: StateFlow<KasirUiState> = _uiState.asStateFlow()

    fun onPageStarted(url: String?) {
        _uiState.update { state ->
            state.copy(
                currentUrl = url ?: state.currentUrl,
                isLoading = true,
                loadState = if (state.loadState is WebLoadState.Error) {
                    WebLoadState.Loading
                } else {
                    state.loadState
                }
            )
        }
    }

    fun onProgressChanged(progress: Int) {
        _uiState.update { state ->
            val finished = progress >= 100
            state.copy(
                progress = progress.coerceIn(0, 100),
                isLoading = !finished,
                hasFinishedInitialLoad = state.hasFinishedInitialLoad || progress >= 85
            )
        }
    }

    fun onPageFinished(url: String?, title: String?, canGoBack: Boolean) {
        _uiState.update { state ->
            state.copy(
                currentUrl = url ?: state.currentUrl,
                pageTitle = title.orEmpty(),
                canGoBack = canGoBack,
                progress = 100,
                isLoading = false,
                hasFinishedInitialLoad = true,
                loadState = if (state.loadState is WebLoadState.Error) {
                    state.loadState
                } else {
                    WebLoadState.Ready
                }
            )
        }
    }

    fun onHistoryChanged(canGoBack: Boolean) {
        _uiState.update { it.copy(canGoBack = canGoBack) }
    }

    fun onPageError(description: String?) {
        _uiState.update {
            it.copy(
                isLoading = false,
                progress = 100,
                hasFinishedInitialLoad = true,
                loadState = WebLoadState.Error(description)
            )
        }
    }

    fun onRenderProcessGone(didCrash: Boolean) {
        _uiState.update { state ->
            val nextCrashCount = state.rendererCrashCount + 1
            if (nextCrashCount <= MAX_AUTO_RECOVERIES) {
                state.copy(
                    rendererCrashCount = nextCrashCount,
                    webViewGeneration = state.webViewGeneration + 1,
                    useSoftwareLayer = true,
                    canGoBack = false,
                    progress = 10,
                    isLoading = true,
                    hasFinishedInitialLoad = false,
                    loadState = WebLoadState.Loading,
                    jsDialog = null
                )
            } else {
                val detail = if (didCrash) {
                    "Renderer crashed. Tap retry to reload."
                } else {
                    "Renderer stopped by system. Tap retry to reload."
                }
                state.copy(
                    rendererCrashCount = nextCrashCount,
                    canGoBack = false,
                    progress = 100,
                    isLoading = false,
                    hasFinishedInitialLoad = true,
                    loadState = WebLoadState.Error(detail),
                    jsDialog = null
                )
            }
        }
    }

    fun onRetryStarted() {
        _uiState.update {
            it.copy(
                isLoading = true,
                progress = 10,
                loadState = WebLoadState.Loading
            )
        }
    }

    fun onRetryWithFreshWebView() {
        _uiState.update {
            it.copy(
                rendererCrashCount = 0,
                webViewGeneration = it.webViewGeneration + 1,
                useSoftwareLayer = true,
                canGoBack = false,
                progress = 10,
                isLoading = true,
                hasFinishedInitialLoad = false,
                loadState = WebLoadState.Loading,
                jsDialog = null
            )
        }
    }

    private companion object {
        const val MAX_AUTO_RECOVERIES = 2
    }

    fun toggleFullscreen() {
        val next = !_uiState.value.isFullscreen
        prefs.edit().putBoolean(KasirConfig.KEY_FULLSCREEN, next).apply()
        _uiState.update { it.copy(isFullscreen = next) }
    }

    fun toggleKeepScreenOn() {
        val next = !_uiState.value.keepScreenOn
        prefs.edit().putBoolean(KasirConfig.KEY_KEEP_SCREEN_ON, next).apply()
        _uiState.update { it.copy(keepScreenOn = next) }
    }

    fun showJsAlert(message: String, result: JsResult) {
        _uiState.update { it.copy(jsDialog = JsDialogState.Alert(message, result)) }
    }

    fun showJsConfirm(message: String, result: JsResult) {
        _uiState.update { it.copy(jsDialog = JsDialogState.Confirm(message, result)) }
    }

    fun dismissJsDialog(confirmed: Boolean) {
        val dialog = _uiState.value.jsDialog
        _uiState.update { it.copy(jsDialog = null) }
        when (dialog) {
            is JsDialogState.Alert -> dialog.result.confirm()
            is JsDialogState.Confirm -> if (confirmed) dialog.result.confirm() else dialog.result.cancel()
            null -> Unit
        }
    }
}
