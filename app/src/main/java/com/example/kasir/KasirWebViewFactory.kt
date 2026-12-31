package com.example.kasir

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.print.PrintAttributes
import android.print.PrintManager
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
    private val onPrintTextRequested: (String) -> Unit
) {
    @JavascriptInterface
    fun print() {
        onPrintRequested()
    }

    @JavascriptInterface
    fun printText(text: String?) {
        if (!text.isNullOrBlank()) {
            onPrintTextRequested(text)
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
        onPrintTextRequested: (String) -> Unit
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
            cacheMode = WebSettings.LOAD_DEFAULT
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
                onPrintTextRequested = { text -> webView.post { onPrintTextRequested(text) } }
            ),
            KasirConfig.PRINT_BRIDGE_NAME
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
                onPageStarted(url)
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                injectPrintOverride(view)
                CookieManager.getInstance().flush()
                onPageFinished(url, view?.title, view?.canGoBack() == true)
            }

            override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                super.doUpdateVisitedHistory(view, url, isReload)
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
                var target = document.querySelector('[data-receipt], .receipt, .struk, main') || document.body;
                return target ? target.innerText : '';
            })();
        """.trimIndent()
        webView.evaluateJavascript(script) { raw ->
            val unescaped = decodeJsString(raw)
            onResult(unescaped)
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

    private fun injectPrintOverride(view: WebView?) {
        val script = """
            (function() {
                if (window.AndroidPrinter && !window.__judesPrintHooked) {
                    window.__judesPrintHooked = true;
                    window.print = function() {
                        window.AndroidPrinter.print();
                    };
                }
            })();
        """.trimIndent()
        view?.evaluateJavascript(script, null)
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

    fun printWebPage(context: Context, webView: WebView) {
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
            val jobName = "${context.getString(R.string.brand_title)} Kasir"
            val printAdapter = webView.createPrintDocumentAdapter(jobName)
            val attributes = PrintAttributes.Builder()
                .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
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
}
