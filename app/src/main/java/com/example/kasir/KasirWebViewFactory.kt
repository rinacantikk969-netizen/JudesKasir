package com.example.kasir

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.print.PrintAttributes
import android.print.PrintManager
import android.util.Base64
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.JsResult
import android.webkit.RenderProcessGoneDetail
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import com.example.R

class KasirPrintBridge(
    private val onPrintRequested: () -> Unit,
    private val onPrintHtmlRequested: (String) -> Unit,
    private val onPrintTextRequested: (String) -> Unit,
    private val onWriteEscPosBytes: (ByteArray) -> Unit,
    private val onRequestBluetoothPrinter: () -> Boolean,
    private val onRequestBluetoothPrinterAsync: (String) -> Unit,
    private val onIsBluetoothAvailable: () -> Boolean,
    private val onRequestUsbPrinter: () -> Boolean,
    private val onGetSelectedPrinterJson: () -> String
) {
    @JavascriptInterface
    fun print() {
        onPrintRequested()
    }

    @JavascriptInterface
    fun printHtml(html: String?) {
        if (!html.isNullOrBlank()) {
            onPrintHtmlRequested(html)
        } else {
            onPrintRequested()
        }
    }

    @JavascriptInterface
    fun printText(text: String?) {
        if (!text.isNullOrBlank()) {
            onPrintTextRequested(text)
        }
    }

    @JavascriptInterface
    fun writeEscPosBase64(base64: String?) {
        if (base64.isNullOrBlank()) return
        try {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            if (bytes.isNotEmpty()) {
                onWriteEscPosBytes(bytes)
            }
        } catch (_: IllegalArgumentException) {
            // Ignore malformed payload chunks
        }
    }

    @JavascriptInterface
    fun requestBluetoothPrinter(): Boolean = onRequestBluetoothPrinter()

    @JavascriptInterface
    fun requestBluetoothPrinterAsync(requestId: String?) {
        val safeId = requestId?.trim().orEmpty()
        if (safeId.isNotEmpty()) {
            onRequestBluetoothPrinterAsync(safeId)
        }
    }

    @JavascriptInterface
    fun isBluetoothAvailable(): Boolean = onIsBluetoothAvailable()

    @JavascriptInterface
    fun requestUsbPrinter(): Boolean = onRequestUsbPrinter()

    @JavascriptInterface
    fun getSelectedPrinterJson(): String = onGetSelectedPrinterJson()
}

class KasirMenuBridge(
    private val onGetOverridesJson: () -> String,
    private val onSavePriceOverride: (
        originalName: String,
        displayName: String,
        customPrice: Long,
        originalPrice: Long,
        category: String
    ) -> Unit,
    private val onGetStorageSnapshotJson: () -> String,
    private val onSaveStorageSnapshot: (key: String, value: String) -> Unit
) {
    @JavascriptInterface
    fun getOverridesJson(): String = onGetOverridesJson()

    @JavascriptInterface
    fun savePriceOverride(
        originalName: String?,
        displayName: String?,
        customPrice: Double,
        originalPrice: Double,
        category: String?
    ) {
        val cleanOrig = originalName?.trim().orEmpty()
        val price = customPrice.toLong()
        if (cleanOrig.isEmpty() || price <= 0L) return
        val cleanDisplay = displayName?.trim().orEmpty().ifEmpty { cleanOrig }
        onSavePriceOverride(
            cleanOrig,
            cleanDisplay,
            price,
            originalPrice.toLong().coerceAtLeast(0L),
            category?.trim().orEmpty()
        )
    }

    @JavascriptInterface
    fun getStorageSnapshotJson(): String = onGetStorageSnapshotJson()

    @JavascriptInterface
    fun saveStorageSnapshot(key: String?, value: String?) {
        val cleanKey = key?.trim().orEmpty()
        val cleanValue = value.orEmpty()
        if (cleanKey.isNotEmpty() && cleanValue.isNotEmpty()) {
            onSaveStorageSnapshot(cleanKey, cleanValue)
        }
    }
}

object KasirWebViewHelper {

    private const val TAG = "KasirWebView"

    @SuppressLint("SetJavaScriptEnabled")
    fun createConfiguredWebView(
        context: Context,
        initialUrl: String = KasirConfig.KASIR_URL,
        useSoftwareLayer: Boolean = false,
        textZoom: Int = 100,
        isOnline: Boolean = true,
        onPageStarted: (String?) -> Unit,
        onProgressChanged: (Int) -> Unit,
        onPageFinished: (String?, String?, Boolean) -> Unit,
        onHistoryChanged: (Boolean) -> Unit,
        onPageError: (String?) -> Unit,
        onRenderProcessGone: (Boolean) -> Unit,
        onJsAlert: (String, JsResult) -> Unit,
        onJsConfirm: (String, JsResult) -> Unit,
        onFileChooser: (ValueCallback<Array<Uri>>?, Intent?) -> Boolean,
        onPrintRequested: (WebView) -> Unit,
        onPrintHtmlRequested: (String) -> Unit,
        onPrintTextRequested: (String) -> Unit,
        onWriteEscPosBytes: (ByteArray) -> Unit,
        onRequestBluetoothPrinter: () -> Boolean,
        onRequestBluetoothPrinterAsync: (String) -> Unit,
        onIsBluetoothAvailable: () -> Boolean,
        onRequestUsbPrinter: () -> Boolean,
        onGetSelectedPrinterJson: () -> String,
        onGetMenuOverridesJson: () -> String = { "[]" },
        onSaveMenuPriceOverride: (
            originalName: String,
            displayName: String,
            customPrice: Long,
            originalPrice: Long,
            category: String
        ) -> Unit = { _, _, _, _, _ -> },
        onGetMenuStorageSnapshotJson: () -> String = { "{}" },
        onSaveMenuStorageSnapshot: (key: String, value: String) -> Unit = { _, _ -> }
    ): WebView {
        val webView = WebView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
            isVerticalScrollBarEnabled = true
            isHorizontalScrollBarEnabled = false
            if (useSoftwareLayer) {
                setLayerType(View.LAYER_TYPE_SOFTWARE, null)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, true)
            }
        }

        CookieManager.getInstance().apply {
            setAcceptCookie(true)
            setAcceptThirdPartyCookies(webView, true)
        }

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            loadsImagesAutomatically = true
            useWideViewPort = true
            loadWithOverviewMode = true
            setSupportZoom(false)
            displayZoomControls = false
            builtInZoomControls = false
            this.textZoom = textZoom.coerceIn(85, 125)
            cacheMode = if (isOnline) {
                WebSettings.LOAD_DEFAULT
            } else {
                WebSettings.LOAD_CACHE_ELSE_NETWORK
            }
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            mediaPlaybackRequiresUserGesture = false
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
            allowFileAccess = false
            allowContentAccess = true
        }

        webView.addJavascriptInterface(
            KasirPrintBridge(
                onPrintRequested = { webView.post { onPrintRequested(webView) } },
                onPrintHtmlRequested = { html -> webView.post { onPrintHtmlRequested(html) } },
                onPrintTextRequested = { text -> webView.post { onPrintTextRequested(text) } },
                onWriteEscPosBytes = { bytes -> onWriteEscPosBytes(bytes) },
                onRequestBluetoothPrinter = { onRequestBluetoothPrinter() },
                onRequestBluetoothPrinterAsync = { reqId ->
                    webView.post { onRequestBluetoothPrinterAsync(reqId) }
                },
                onIsBluetoothAvailable = { onIsBluetoothAvailable() },
                onRequestUsbPrinter = { onRequestUsbPrinter() },
                onGetSelectedPrinterJson = { onGetSelectedPrinterJson() }
            ),
            KasirConfig.PRINT_BRIDGE_NAME
        )

        webView.addJavascriptInterface(
            KasirMenuBridge(
                onGetOverridesJson = { onGetMenuOverridesJson() },
                onSavePriceOverride = { orig, display, price, origPrice, cat ->
                    webView.post {
                        onSaveMenuPriceOverride(orig, display, price, origPrice, cat)
                    }
                },
                onGetStorageSnapshotJson = { onGetMenuStorageSnapshotJson() },
                onSaveStorageSnapshot = { key, value ->
                    webView.post { onSaveMenuStorageSnapshot(key, value) }
                }
            ),
            KasirConfig.MENU_BRIDGE_NAME
        )

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean {
                val uri = request?.url ?: return false
                return handleUri(context, uri)
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                super.onPageStarted(view, url, favicon)
                injectPrinterBridge(view)
                onPageStarted(url)
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                injectPrinterBridge(view)
                CookieManager.getInstance().flush()
                onPageFinished(url, view?.title, view?.canGoBack() == true)
            }

            override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                super.doUpdateVisitedHistory(view, url, isReload)
                injectPrinterBridge(view)
                onHistoryChanged(view?.canGoBack() == true)
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?
            ) {
                super.onReceivedError(view, request, error)
                if (request?.isForMainFrame == true) {
                    val desc = error?.description?.toString()
                    onPageError(desc)
                }
            }

            override fun onRenderProcessGone(
                view: WebView?,
                detail: RenderProcessGoneDetail?
            ): Boolean {
                val didCrash = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    detail?.didCrash() == true
                } else {
                    true
                }
                Log.w(TAG, "WebView renderer process gone (didCrash=$didCrash). Recovering...")
                destroyWebViewSafely(view)
                onRenderProcessGone(didCrash)
                return true
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                super.onProgressChanged(view, newProgress)
                if (newProgress in 10..60) {
                    injectPrinterBridge(view)
                }
                onProgressChanged(newProgress)
            }

            override fun onJsAlert(
                view: WebView?,
                url: String?,
                message: String?,
                result: JsResult?
            ): Boolean {
                return if (result != null) {
                    onJsAlert(message.orEmpty(), result)
                    true
                } else {
                    false
                }
            }

            override fun onJsConfirm(
                view: WebView?,
                url: String?,
                message: String?,
                result: JsResult?
            ): Boolean {
                return if (result != null) {
                    onJsConfirm(message.orEmpty(), result)
                    true
                } else {
                    false
                }
            }

            override fun onShowFileChooser(
                webView: WebView?,
                filePathCallback: ValueCallback<Array<Uri>>?,
                fileChooserParams: FileChooserParams?
            ): Boolean {
                val intent = try {
                    fileChooserParams?.createIntent()
                } catch (_: Exception) {
                    null
                }
                return onFileChooser(filePathCallback, intent)
            }
        }

        val safeUrl = initialUrl.takeIf { isAllowedUrl(it) } ?: KasirConfig.KASIR_URL
        webView.loadUrl(safeUrl)
        return webView
    }

    private fun isAllowedUrl(url: String): Boolean {
        val uri = try {
            Uri.parse(url)
        } catch (_: Exception) {
            return false
        }
        val scheme = uri.scheme?.lowercase().orEmpty()
        val host = uri.host?.lowercase().orEmpty()
        return (scheme == "https" || scheme == "http") && host == KasirConfig.ALLOWED_HOST
    }

    fun destroyWebViewSafely(webView: WebView?) {
        if (webView == null) return
        try {
            webView.stopLoading()
            webView.removeJavascriptInterface(KasirConfig.PRINT_BRIDGE_NAME)
            webView.removeJavascriptInterface(KasirConfig.MENU_BRIDGE_NAME)
            (webView.parent as? ViewGroup)?.removeView(webView)
            webView.onPause()
            webView.removeAllViews()
            webView.destroy()
        } catch (t: Throwable) {
            Log.w(TAG, "Ignored error while destroying WebView: ${t.message}")
        }
    }

    fun extractPageText(webView: WebView, onResult: (String) -> Unit) {
        val script = """
            (function() {
                var target = document.querySelector('[data-receipt], #print-area, #receipt, .print-area, .receipt, .struk, main') || document.body;
                return target ? target.innerText : '';
            })();
        """.trimIndent()
        webView.evaluateJavascript(script) { raw ->
            val unescaped = decodeJsString(raw)
            onResult(unescaped)
        }
    }

    fun extractPrintableHtml(webView: WebView, onResult: (String) -> Unit) {
        val script = """
            (function() {
                var styles = '';
                var styleNodes = document.querySelectorAll('style, link[rel="stylesheet"]');
                for (var i = 0; i < styleNodes.length; i++) {
                    styles += styleNodes[i].outerHTML + '\n';
                }
                var target = document.querySelector('[data-receipt], #print-area, #receipt, .print-area, .receipt, .struk');
                if (!target) return '';
                return '<!DOCTYPE html><html><head><meta charset="utf-8">' + styles + '</head><body>' + target.outerHTML + '</body></html>';
            })();
        """.trimIndent()
        webView.evaluateJavascript(script) { raw ->
            onResult(decodeJsString(raw))
        }
    }

    private fun decodeJsString(raw: String?): String {
        if (raw.isNullOrBlank() || raw == "null") return ""
        return try {
            org.json.JSONTokener(raw).nextValue()?.toString().orEmpty()
        } catch (_: Exception) {
            raw.trim('"')
        }
    }

    private fun injectPrinterBridge(view: WebView?) {
        view?.evaluateJavascript(KasirPrinterBridgeScript.SCRIPT, null)
        view?.evaluateJavascript(KasirMenuPriceBridgeScript.SCRIPT, null)
    }

    private fun handleUri(context: Context, uri: Uri): Boolean {
        val scheme = uri.scheme?.lowercase().orEmpty()
        val host = uri.host?.lowercase().orEmpty()

        // Keep all same-host cashier pages inside the WebView
        if ((scheme == "https" || scheme == "http") && host == KasirConfig.ALLOWED_HOST) {
            return false
        }

        // Handle WhatsApp, dialer, email, and other external web links safely
        if (scheme == "https" || scheme == "http" || scheme == "whatsapp" ||
            scheme == "tel" || scheme == "mailto"
        ) {
            openExternalUri(context, uri)
            return true
        }

        return true
    }

    fun openExternalUrl(context: Context, url: String) {
        openExternalUri(context, Uri.parse(url))
    }

    private fun openExternalUri(context: Context, uri: Uri) {
        val action = when (uri.scheme?.lowercase()) {
            "tel" -> Intent.ACTION_DIAL
            "mailto" -> Intent.ACTION_SENDTO
            else -> Intent.ACTION_VIEW
        }
        try {
            val intent = Intent(action, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(
                context,
                context.getString(R.string.toast_external_error),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    fun printWebPage(
        context: Context,
        webView: WebView,
        paperWidth: PaperWidth = PaperWidth.MM_58
    ) {
        try {
            val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
            if (printManager == null) {
                Toast.makeText(
                    context,
                    context.getString(R.string.toast_print_error),
                    Toast.LENGTH_SHORT
                ).show()
                return
            }
            val jobName = "${context.getString(R.string.brand_title)} Struk"
            val printAdapter = webView.createPrintDocumentAdapter(jobName)
            val mediaSize = thermalMediaSize(paperWidth)
            val attributes = PrintAttributes.Builder()
                .setMediaSize(mediaSize)
                .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                .build()
            printManager.print(jobName, printAdapter, attributes)
        } catch (_: Exception) {
            Toast.makeText(
                context,
                context.getString(R.string.toast_print_error),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun printHtmlToSystemDialog(
        context: Context,
        rawHtml: String,
        paperWidth: PaperWidth
    ) {
        val wrapped = KasirPrinterBridgeScript.wrapReceiptHtml(rawHtml, paperWidth.mm)
        val printWebView = WebView(context)
        printWebView.settings.javaScriptEnabled = false
        printWebView.settings.loadsImagesAutomatically = true
        printWebView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                Handler(Looper.getMainLooper()).postDelayed({
                    if (view != null) {
                        printWebPage(context, view, paperWidth)
                    }
                }, 180L)
            }
        }
        printWebView.loadDataWithBaseURL(KasirConfig.BASE_URL, wrapped, "text/html", "UTF-8", null)
    }

    /**
     * Renders captured web receipt HTML offscreen at exact thermal dot width
     * (384px for 58mm, 576px for 80mm) and encodes it into ESC/POS raster bytes
     * so the printed thermal receipt matches Chrome pixel-for-pixel.
     */
    @SuppressLint("SetJavaScriptEnabled")
    fun renderReceiptHtmlToEscPos(
        context: Context,
        rawHtml: String,
        paperWidth: PaperWidth,
        darkness: PrintDarkness = PrintDarkness.NORMAL,
        feedLines: Int = 4,
        onRendered: (Result<ByteArray>) -> Unit
    ) {
        val targetWidthPx = if (paperWidth == PaperWidth.MM_80) 576 else 384
        val wrapped = KasirPrinterBridgeScript.wrapReceiptHtml(rawHtml, paperWidth.mm)
        val offscreen = WebView(context)
        offscreen.setLayerType(View.LAYER_TYPE_SOFTWARE, null)
        offscreen.setInitialScale(100)
        offscreen.settings.javaScriptEnabled = false
        offscreen.settings.loadsImagesAutomatically = true
        offscreen.settings.useWideViewPort = false
        offscreen.settings.cacheMode = WebSettings.LOAD_CACHE_ELSE_NETWORK
        offscreen.layout(0, 0, targetWidthPx, 100)

        val mainHandler = Handler(Looper.getMainLooper())
        var completed = false

        fun captureAndEncode(view: WebView) {
            if (completed) return
            completed = true
            try {
                val contentHeightCss = view.contentHeight.coerceAtLeast(80)
                val densityScale = view.resources.displayMetrics.density.coerceAtLeast(1f)
                val measuredHeight = (contentHeightCss * densityScale)
                    .toInt()
                    .coerceIn(100, 2600)
                view.measure(
                    View.MeasureSpec.makeMeasureSpec(targetWidthPx, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(measuredHeight, View.MeasureSpec.EXACTLY)
                )
                view.layout(0, 0, targetWidthPx, measuredHeight)
                val bitmap = Bitmap.createBitmap(
                    targetWidthPx,
                    measuredHeight,
                    Bitmap.Config.ARGB_8888
                )
                val canvas = Canvas(bitmap)
                canvas.drawColor(android.graphics.Color.WHITE)
                view.draw(canvas)
                destroyWebViewSafely(view)

                // Encode monochrome raster off the main UI thread so the UI never stalls
                Thread {
                    try {
                        val escPos = EscPosRasterEncoder.encodeBitmap(
                            bitmap = bitmap,
                            threshold = darkness.threshold,
                            feedLines = feedLines
                        )
                        mainHandler.post { onRendered(Result.success(escPos)) }
                    } catch (e: Exception) {
                        mainHandler.post { onRendered(Result.failure(e)) }
                    } finally {
                        bitmap.recycle()
                    }
                }.start()
            } catch (e: Exception) {
                destroyWebViewSafely(view)
                onRendered(Result.failure(e))
            }
        }

        val watchdog = Runnable { captureAndEncode(offscreen) }
        mainHandler.postDelayed(watchdog, 700L)

        offscreen.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?
            ): android.webkit.WebResourceResponse? {
                val host = request?.url?.host?.lowercase().orEmpty()
                if (host.contains("fonts.googleapis.com") ||
                    host.contains("fonts.gstatic.com") ||
                    host.contains("google-analytics.com") ||
                    host.contains("googletagmanager.com")
                ) {
                    return android.webkit.WebResourceResponse(
                        "text/css",
                        "UTF-8",
                        java.io.ByteArrayInputStream(ByteArray(0))
                    )
                }
                return super.shouldInterceptRequest(view, request)
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                if (completed || view == null) return
                mainHandler.removeCallbacks(watchdog)
                mainHandler.postDelayed({ captureAndEncode(view) }, 40L)
            }
        }
        offscreen.loadDataWithBaseURL(KasirConfig.BASE_URL, wrapped, "text/html", "UTF-8", null)
    }

    fun applyNetworkCacheMode(webView: WebView?, isOnline: Boolean) {
        webView ?: return
        webView.settings.cacheMode = if (isOnline) {
            WebSettings.LOAD_DEFAULT
        } else {
            WebSettings.LOAD_CACHE_ELSE_NETWORK
        }
    }

    fun resolveBluetoothRequest(webView: WebView?, requestId: String, printerJson: String) {
        webView ?: return
        val safeId = org.json.JSONObject.quote(requestId)
        val safeJson = org.json.JSONObject.quote(printerJson)
        val js = "window.__judesResolveBtRequest && window.__judesResolveBtRequest($safeId, $safeJson);"
        webView.post { webView.evaluateJavascript(js, null) }
    }

    fun rejectBluetoothRequest(webView: WebView?, requestId: String, reason: String) {
        webView ?: return
        val safeId = org.json.JSONObject.quote(requestId)
        val safeReason = org.json.JSONObject.quote(reason)
        val js = "window.__judesRejectBtRequest && window.__judesRejectBtRequest($safeId, $safeReason);"
        webView.post { webView.evaluateJavascript(js, null) }
    }

    fun pushMenuOverrides(webView: WebView?, overridesJson: String) {
        webView ?: return
        val safeJson = org.json.JSONObject.quote(overridesJson)
        val js = "window.__judesUpdateMenuOverrides && window.__judesUpdateMenuOverrides($safeJson);"
        webView.post { webView.evaluateJavascript(js, null) }
    }

    fun scrapeMenuItemsFromWeb(
        webView: WebView?,
        onResult: (List<ScrapedWebMenuItem>) -> Unit
    ) {
        if (webView == null) {
            onResult(emptyList())
            return
        }
        val js = "(function(){ return window.__judesScrapeMenuItems ? window.__judesScrapeMenuItems() : '[]'; })();"
        webView.evaluateJavascript(js) { raw ->
            val unescaped = decodeJsString(raw)
            onResult(MenuPriceOverrideCodec.decodeScrapedItems(unescaped))
        }
    }

    private fun thermalMediaSize(paperWidth: PaperWidth): PrintAttributes.MediaSize {
        return if (paperWidth == PaperWidth.MM_80) {
            PrintAttributes.MediaSize("THERMAL_80MM", "Thermal 80mm", 3150, 11811)
        } else {
            PrintAttributes.MediaSize("THERMAL_58MM", "Thermal 58mm", 2283, 11811)
        }
    }
}
