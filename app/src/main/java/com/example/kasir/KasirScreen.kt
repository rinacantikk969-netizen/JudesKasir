package com.example.kasir

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.view.WindowManager
import android.webkit.ValueCallback
import android.webkit.WebView
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.kasir.components.ExitFullscreenPill
import com.example.kasir.components.KasirErrorOverlay
import com.example.kasir.components.KasirJsDialog
import com.example.kasir.components.KasirLoadingOverlay
import com.example.kasir.components.KasirTopBar

@Composable
fun KasirScreen(
    viewModel: KasirViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = context as? Activity

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var pendingFileCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }

    // Keep screen awake during busy cashier shifts when enabled
    LaunchedEffect(uiState.keepScreenOn, activity) {
        val window = activity?.window ?: return@LaunchedEffect
        if (uiState.keepScreenOn) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    // File chooser launcher for uploading menu photos / QRIS assets in the web app
    val fileChooserLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val callback = pendingFileCallback
        pendingFileCallback = null
        if (callback != null) {
            val uris = if (result.resultCode == Activity.RESULT_OK) {
                val data = result.data
                when {
                    data?.clipData != null -> {
                        val clip = data.clipData!!
                        Array(clip.itemCount) { i -> clip.getItemAt(i).uri }
                    }
                    data?.data != null -> arrayOf(data.data!!)
                    else -> null
                }
            } else {
                null
            }
            callback.onReceiveValue(uris)
        }
    }

    // Back navigation walks WebView history first before exiting the app
    BackHandler(enabled = uiState.canGoBack) {
        webViewRef?.let { webView ->
            if (webView.canGoBack()) {
                webView.goBack()
                viewModel.onHistoryChanged(webView.canGoBack())
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            AnimatedVisibility(
                visible = !uiState.isFullscreen,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                KasirTopBar(
                    canGoBack = uiState.canGoBack,
                    isLoading = uiState.isLoading,
                    progress = uiState.progress,
                    loadState = uiState.loadState,
                    keepScreenOn = uiState.keepScreenOn,
                    onBack = {
                        webViewRef?.let { webView ->
                            if (webView.canGoBack()) {
                                webView.goBack()
                                viewModel.onHistoryChanged(webView.canGoBack())
                            }
                        }
                    },
                    onHome = {
                        viewModel.onRetryStarted()
                        webViewRef?.loadUrl(KasirConfig.KASIR_URL)
                    },
                    onReload = {
                        viewModel.onRetryStarted()
                        webViewRef?.reload()
                    },
                    onPrint = {
                        webViewRef?.let { KasirWebViewHelper.printWebPage(context, it) }
                    },
                    onEnterFullscreen = { viewModel.toggleFullscreen() },
                    onToggleKeepScreenOn = { viewModel.toggleKeepScreenOn() },
                    onClearCache = {
                        webViewRef?.clearCache(true)
                        Toast.makeText(
                            context,
                            context.getString(R.string.toast_cache_cleared),
                            Toast.LENGTH_SHORT
                        ).show()
                        viewModel.onRetryStarted()
                        webViewRef?.reload()
                    },
                    onOpenInBrowser = {
                        KasirWebViewHelper.openExternalUrl(context, uiState.currentUrl)
                    }
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .then(
                        if (uiState.isFullscreen) {
                            Modifier
                                .statusBarsPadding()
                                .navigationBarsPadding()
                        } else {
                            Modifier.navigationBarsPadding()
                        }
                    )
            ) {
                key(uiState.webViewGeneration) {
                    AndroidView(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("kasir_webview"),
                        factory = { ctx ->
                            KasirWebViewHelper.createConfiguredWebView(
                                context = ctx,
                                initialUrl = uiState.currentUrl,
                                useSoftwareLayer = uiState.useSoftwareLayer,
                                onPageStarted = viewModel::onPageStarted,
                                onProgressChanged = viewModel::onProgressChanged,
                                onPageFinished = viewModel::onPageFinished,
                                onHistoryChanged = viewModel::onHistoryChanged,
                                onPageError = viewModel::onPageError,
                                onRenderProcessGone = { didCrash ->
                                    webViewRef = null
                                    viewModel.onRenderProcessGone(didCrash)
                                },
                                onJsAlert = viewModel::showJsAlert,
                                onJsConfirm = viewModel::showJsConfirm,
                                onFileChooser = { callback, intent ->
                                    pendingFileCallback?.onReceiveValue(null)
                                    pendingFileCallback = callback
                                    val launchIntent = intent ?: Intent(Intent.ACTION_GET_CONTENT).apply {
                                        addCategory(Intent.CATEGORY_OPENABLE)
                                        type = "*/*"
                                    }
                                    try {
                                        fileChooserLauncher.launch(launchIntent)
                                        true
                                    } catch (_: Exception) {
                                        pendingFileCallback?.onReceiveValue(null)
                                        pendingFileCallback = null
                                        false
                                    }
                                },
                                onPrintRequested = { wv ->
                                    KasirWebViewHelper.printWebPage(ctx, wv)
                                }
                            ).also { webViewRef = it }
                        },
                        update = { webView ->
                            webViewRef = webView
                        },
                        onRelease = { webView ->
                            if (webViewRef === webView) {
                                webViewRef = null
                            }
                            KasirWebViewHelper.destroyWebViewSafely(webView)
                        }
                    )
                }
            }
        }

        // Branded initial loading screen while the cashier app warms up
        AnimatedVisibility(
            visible = !uiState.hasFinishedInitialLoad && uiState.loadState !is WebLoadState.Error,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            KasirLoadingOverlay(progress = uiState.progress)
        }

        // Friendly retry view on network / load errors
        AnimatedVisibility(
            visible = uiState.loadState is WebLoadState.Error,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            val detail = (uiState.loadState as? WebLoadState.Error)?.description
            KasirErrorOverlay(
                detail = detail,
                onRetry = {
                    val target = webViewRef
                    if (target != null && uiState.rendererCrashCount == 0) {
                        viewModel.onRetryStarted()
                        target.loadUrl(KasirConfig.KASIR_URL)
                    } else {
                        viewModel.onRetryWithFreshWebView()
                    }
                },
                onOpenBrowser = {
                    KasirWebViewHelper.openExternalUrl(context, KasirConfig.KASIR_URL)
                }
            )
        }

        // Subtle corner control to restore the top bar when in fullscreen cashier mode
        AnimatedVisibility(
            visible = uiState.isFullscreen,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopEnd)
        ) {
            ExitFullscreenPill(
                onClick = { viewModel.toggleFullscreen() }
            )
        }

        // Material 3 dialogs replacing legacy browser alert/confirm popups
        uiState.jsDialog?.let { dialogState ->
            KasirJsDialog(
                state = dialogState,
                onDismiss = { confirmed -> viewModel.dismissJsDialog(confirmed) }
            )
        }
    }
}
