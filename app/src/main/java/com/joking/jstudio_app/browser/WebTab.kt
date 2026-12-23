package com.joking.jstudio_app.browser


import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.os.Message
import android.util.Log
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.joking.jstudio_app.browser.cdp.WebDevtools
import com.joking.jstudio_app.browser.security.ExternalLink
import com.joking.jstudio_app.browser.security.UrlPolicy
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

@SuppressLint("SetJavaScriptEnabled")
class WebTab(
    context: Context,
    val id: String,
    ownerSessionId: String,
    val devtools: WebDevtools = BrowserEngine.of(context).devtools,
) {
    interface Listener {
        fun onPageFinished(tab: WebTab) {}
        fun onCrashed(tab: WebTab) {}
        fun onExternalLink(tab: WebTab, link: ExternalLink) {}
        fun onCreateWindow(tab: WebTab, isUserGesture: Boolean, resultMsg: Message): Boolean = false
        fun onPopupRefused(tab: WebTab, url: String) {}
        fun onCloseWindow(tab: WebTab) {}
        fun onDownload(tab: WebTab, url: String, userAgent: String, contentDisposition: String?, mime: String?) {}
        fun onPageChanged(tab: WebTab) {}
        fun onDialog(tab: WebTab) {}
    }

    var ownerSessionId: String = ownerSessionId
        internal set

    val view: WebView = WebView(context)

    val dialogs = PageDialogs()

    var listener: Listener? = null

    var popupOpener: String? = null

    private var popupCommitted = false

    var loading: Boolean = false
        private set

    var pendingUrl: String? = null

    var progress: Int = 0
        private set

    var lastLoadFinished: Boolean = false
        private set

    var httpErrorStatus: Int? = null
        private set

    var mainFrameError: String? = null
        private set

    val error: String? get() = mainFrameError

    fun canGoBack(): Boolean = view.canGoBack()

    fun canGoForward(): Boolean = view.canGoForward()

    var loadBecameDownload: Boolean = false
        private set

    var lastExternalLink: ExternalLink? = null
        private set

    @Volatile var destroyed: Boolean = false
        private set

    @Volatile var crashed: Boolean = false
        private set

    @Volatile var reclaimed: Boolean = false
        private set

    private var pending: CompletableDeferred<Boolean>? = null
    private var fileChooserCallback: ValueCallback<Array<Uri>>? = null
    private var armed = false
    private var mainFrameFailed = false
    private var mainUrl: String? = null
    private var lastProgressNotified = -1

    init {
        if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
            ProfileStore.getInstance().getOrCreateProfile(PROFILE)
            WebViewCompat.setProfile(view, PROFILE)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching { view.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false) }
        }
        view.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = true
            allowContentAccess = false
            @Suppress("DEPRECATION")
            allowFileAccessFromFileURLs = false
            @Suppress("DEPRECATION")
            allowUniversalAccessFromFileURLs = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            safeBrowsingEnabled = true
            @Suppress("DEPRECATION")
            saveFormData = false
            setGeolocationEnabled(false)
            setSupportMultipleWindows(true)
            javaScriptCanOpenWindowsAutomatically = false
        }
        devtools.prepare(this, context)
        cookieManager().setAcceptThirdPartyCookies(view, false)
        view.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(v: WebView, request: WebResourceRequest): Boolean {
                val url = request.url.toString()
                if (request.isForMainFrame && refusePopup(url)) return true
                UrlPolicy.external(url)?.let { link ->
                    if (request.isForMainFrame) {
                        lastExternalLink = link
                        listener?.onExternalLink(this@WebTab, link)
                    }
                    return true
                }
                return false
            }

            override fun onPageStarted(v: WebView, url: String?, favicon: Bitmap?) {
                if (url != null && refusePopup(url)) {
                    v.stopLoading()
                    return
                }
                loading = true
                armed = true
                progress = 0
                lastProgressNotified = -1
                mainFrameFailed = false
                mainFrameError = null
                httpErrorStatus = null
                mainUrl = url
                devtools.onPageStarted(this@WebTab, url)
                listener?.onPageChanged(this@WebTab)
            }

            override fun doUpdateVisitedHistory(v: WebView, url: String?, isReload: Boolean) {
                listener?.onPageChanged(this@WebTab)
            }

            override fun onPageCommitVisible(v: WebView, url: String?) {
                if (url != null && refusePopup(url)) v.stopLoading()
            }

            override fun onPageFinished(v: WebView, url: String?) {
                if (!armed) return
                loading = false
                finish(!mainFrameFailed)
                listener?.onPageFinished(this@WebTab)
            }

            override fun onReceivedError(v: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (request.isForMainFrame) {
                    mainFrameFailed = true
                    mainFrameError = error.description?.toString()?.takeIf { it.isNotBlank() } ?: "net::error ${error.errorCode}"
                }
            }

            override fun onReceivedHttpError(v: WebView, request: WebResourceRequest, response: WebResourceResponse) {
                if (request.isForMainFrame) {
                    httpErrorStatus = response.statusCode
                    mainFrameFailed = true
                }
            }

            override fun onReceivedSslError(v: WebView, handler: SslErrorHandler, error: SslError) {
                handler.cancel()
                if (error.url == mainUrl) {
                    mainFrameFailed = true
                    mainFrameError = "certificate_error ${error.primaryError}"
                }
            }

            override fun onRenderProcessGone(v: WebView, detail: RenderProcessGoneDetail): Boolean {
                Log.w(TAG, "renderer gone for tab $id crashed=${detail.didCrash()}")
                crashed = true
                reclaimed = !detail.didCrash()
                loading = false
                (view.parent as? ViewGroup)?.removeView(view)
                finish(false)
                listener?.onCrashed(this@WebTab)
                return true
            }
        }
        view.webChromeClient = object : WebChromeClient() {
            override fun onCreateWindow(v: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message?): Boolean {
                if (resultMsg == null) return false
                return listener?.onCreateWindow(this@WebTab, isUserGesture, resultMsg) ?: false
            }

            override fun onCloseWindow(window: WebView) {
                listener?.onCloseWindow(this@WebTab)
            }

            override fun onProgressChanged(v: WebView, newProgress: Int) {
                progress = newProgress
                if (shouldNotifyProgress(lastProgressNotified, newProgress)) {
                    lastProgressNotified = newProgress
                    listener?.onPageChanged(this@WebTab)
                }
            }

            override fun onReceivedTitle(v: WebView, title: String?) {
                listener?.onPageChanged(this@WebTab)
            }

            override fun onShowFileChooser(
                v: WebView,
                filePathCallback: ValueCallback<Array<Uri>>,
                fileChooserParams: FileChooserParams,
            ): Boolean {
                fileChooserCallback?.let { runCatching { it.onReceiveValue(null) } }
                fileChooserCallback = filePathCallback
                val intent = runCatching { fileChooserParams.createIntent() }.getOrNull()
                if (intent == null) {
                    fileChooserCallback = null
                    return false
                }
                val ok = WebFileChooser.request(intent) { uris ->
                    fileChooserCallback?.let { cb -> runCatching { cb.onReceiveValue(uris) } }
                    fileChooserCallback = null
                }
                if (!ok) {
                    fileChooserCallback = null
                    runCatching { filePathCallback.onReceiveValue(null) }
                    return false
                }
                return true
            }

            override fun onJsAlert(v: WebView, url: String?, message: String?, result: JsResult): Boolean =
                held(PageDialog.ALERT, message, null, result)

            override fun onJsConfirm(v: WebView, url: String?, message: String?, result: JsResult): Boolean =
                held(PageDialog.CONFIRM, message, null, result)

            override fun onJsPrompt(v: WebView, url: String?, message: String?, defaultValue: String?, result: JsPromptResult): Boolean =
                held(PageDialog.PROMPT, message, defaultValue, result)

            override fun onJsBeforeUnload(v: WebView, url: String?, message: String?, result: JsResult): Boolean =
                held(PageDialog.BEFORE_UNLOAD, message, null, result)

            override fun onPermissionRequest(request: PermissionRequest) {
                request.deny()
            }

            override fun onGeolocationPermissionsShowPrompt(origin: String?, callback: GeolocationPermissions.Callback?) {
                callback?.invoke(origin, false, false)
            }
        }
        if (ownerSessionId == BrowserEngine.USER_BROWSER_SESSION) {
            view.addJavascriptInterface(BlobDownloadBridge(this), "XimoraBrowser")
            runCatching {
                if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                    WebViewCompat.addDocumentStartJavaScript(view, DOWNLOAD_CAPTURE_SCRIPT, setOf("*"))
                }
            }
        }
        view.setDownloadListener { url, userAgent, contentDisposition, mimetype, _ ->
            val l = listener
            if (l == null) Log.i(TAG, "download ignored on tab $id: ${url.take(80)}")
            else l.onDownload(this, url, userAgent.orEmpty(), contentDisposition, mimetype)
            if (pending != null) {
                loadBecameDownload = true
                loading = false
                finish(false)
            }
        }
    }

    private fun held(kind: String, message: String?, defaultText: String?, result: JsResult): Boolean {
        val text = message.orEmpty().take(PageDialog.MAX_MESSAGE)
        dialogs.open(PageDialog(kind, text, defaultText?.take(PageDialog.MAX_MESSAGE)), object : DialogReply {
            override fun accept(text: String?) {
                view.post { if (result is JsPromptResult && text != null) result.confirm(text) else result.confirm() }
            }
            override fun dismiss() {
                view.post { result.cancel() }
            }
        })
        Log.i(TAG, "page dialog $kind held on tab $id")
        listener?.onDialog(this)
        if (pending != null) finish(true)
        return true
    }

    private fun refusePopup(url: String): Boolean {
        val opener = popupOpener ?: return false
        if (url == "about:blank" || UrlPolicy.sameSite(opener, url)) {
            if (url != "about:blank") popupCommitted = true
            return false
        }
        if (!popupCommitted) listener?.onPopupRefused(this, url)
        else Log.i(TAG, "popup tab $id kept on its site, refused ${url.take(80)}")
        return true
    }

    private fun finish(ok: Boolean) {
        pending?.complete(ok)
        pending = null
        armed = false
    }

    suspend fun load(url: String, timeoutMs: Long = 20_000): Boolean = withContext(Dispatchers.Main) {
        if (crashed) return@withContext false
        UrlPolicy.checkNavigable(url)?.let {
            Log.w(TAG, "refused to load a non-web address on tab $id: $it")
            lastLoadFinished = false
            return@withContext false
        }
        devtools.beforeLoad(this@WebTab, url)
        if (crashed || destroyed) return@withContext false
        finish(false)
        lastExternalLink = null
        lastLoadFinished = false
        mainFrameError = null
        loadBecameDownload = false
        val done = CompletableDeferred<Boolean>()
        pending = done
        loading = true
        view.loadUrl(url)
        val ok = withTimeoutOrNull(timeoutMs) { done.await() }
        lastLoadFinished = ok != null
        if (ok == null) {
            if (pending === done) finish(false)
            view.stopLoading()
            loading = false
        }
        ok ?: false
    }

    fun loadNow(url: String): Boolean {
        UrlPolicy.checkNavigable(url)?.let {
            mainFrameError = it
            return false
        }
        mainFrameError = null
        loadBecameDownload = false
        lastExternalLink = null
        loading = true
        view.loadUrl(url)
        return true
    }

    fun goBack() {
        view.goBack()
    }

    fun goForward() {
        view.goForward()
    }

    fun reload() {
        view.reload()
    }

    fun stop() {
        view.stopLoading()
        loading = false
    }

    fun destroy() {
        if (destroyed) return
        destroyed = true
        fileChooserCallback?.let { runCatching { it.onReceiveValue(null) } }
        fileChooserCallback = null
        dialogs.close()
        devtools.release(this)
        listener = null
        finish(false)
        (view.parent as? ViewGroup)?.removeView(view)
        view.stopLoading()
        view.destroy()
    }

    private class BlobDownloadBridge(private val tab: WebTab) {
        @android.webkit.JavascriptInterface
        fun onBlob(name: String, mime: String, length: Int) {
            BrowserDownloads.saveBlobPayload(tab, name, mime, length)
        }

        @android.webkit.JavascriptInterface
        fun onBlobError(name: String) {
            Log.w(TAG, "blob download failed on tab ${tab.id}: $name")
        }
    }

    companion object {
        private const val TAG = "XimoraWebTab"
        private const val PROFILE = "ximora"

        internal const val PROGRESS_NOTIFY_STEP = 5

        internal fun shouldNotifyProgress(lastNotified: Int, progress: Int): Boolean =
            progress >= 100 || lastNotified < 0 || progress < lastNotified ||
                progress - lastNotified >= PROGRESS_NOTIFY_STEP

        fun cookieManager(): CookieManager =
            if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
                ProfileStore.getInstance().getOrCreateProfile(PROFILE).cookieManager
            } else {
                CookieManager.getInstance()
            }

        fun webStorage(): WebStorage =
            if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
                ProfileStore.getInstance().getOrCreateProfile(PROFILE).webStorage
            } else {
                WebStorage.getInstance()
            }

        private val DOWNLOAD_CAPTURE_SCRIPT = """
(function () {
  if (window.__xmDlInstalled) return;
  window.__xmDlInstalled = 1;
  document.addEventListener('click', function (e) {
    try {
      var a = e.target && e.target.closest ? e.target.closest('a[href]') : null;
      if (!a) return;
      var href = a.getAttribute('href') || '';
      var name = a.getAttribute('download') || '';
      if (href.indexOf('blob:') === 0) {
        e.preventDefault();
        fetch(href).then(function (r) { return r.blob(); }).then(function (b) {
          var fr = new FileReader();
          fr.onload = function () {
            var s = String(fr.result || '');
            var i = s.indexOf(',');
            var b64 = i >= 0 ? s.slice(i + 1) : '';
            window.__xmDlPayload = b64;
            try { XimoraBrowser.onBlob(name || 'download', b.type || '', b64.length); } catch (err) {}
          };
          fr.onerror = function () { try { XimoraBrowser.onBlobError(name); } catch (err) {} };
          fr.readAsDataURL(b);
        }).catch(function () { try { XimoraBrowser.onBlobError(name); } catch (err) {} });
        return;
      }
      if (href.indexOf('data:') === 0 && a.hasAttribute('download')) {
        e.preventDefault();
        var idx = href.indexOf(',');
        var b64 = idx >= 0 ? href.slice(idx + 1) : '';
        var meta = idx >= 0 ? href.slice(5, idx) : '';
        var mime = (meta.split(';')[0] || 'application/octet-stream');
        window.__xmDlPayload = b64;
        try { XimoraBrowser.onBlob(name || 'download', mime, b64.length); } catch (err) {}
      }
    } catch (err) {}
  }, true);
})()
"""
    }
}
