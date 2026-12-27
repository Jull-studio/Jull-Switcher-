package com.example.webview

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.Context
import android.content.MutableContextWrapper
import android.graphics.Color
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.os.Environment
import android.util.Log
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.ProfileStore
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.example.R
import com.example.muse.MuseUsageParser
import org.json.JSONTokener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

data class WebViewPageState(
    val currentUrl: String = "",
    val pageTitle: String = "",
    val progress: Int = 0,
    val isLoading: Boolean = false,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val errorKind: WebViewErrorKind? = null,
    val errorDetail: String? = null,
)

enum class WebViewErrorKind {
    LOAD_FAILED,
    SSL_BLOCKED,
    RENDERER_GONE,
}

enum class ProfileCleanupResult {
    FULLY_DELETED,
    DATA_CLEARED_ONLY,
    UNSUPPORTED,
}

sealed interface DownloadEvent {
    data class Started(val fileName: String) : DownloadEvent
    data object Unsupported : DownloadEvent
    data class Failed(val fileName: String) : DownloadEvent
}

data class SessionPoolSnapshot(
    val isMultiProfileSupported: Boolean = false,
    val webViewVersion: String? = null,
    val webViewPackageName: String? = null,
    val activeAccountIds: Set<Long> = emptySet(),
    val pageStates: Map<Long, WebViewPageState> = emptyMap(),
)

data class WebViewAcquireResult(
    val webView: WebView?,
    val evictedAccountId: Long? = null,
)

/**
 * Manages strictly isolated WebView instances backed by androidx.webkit ProfileStore.
 *
 * Guarantees:
 * - When WebViewFeature.MULTI_PROFILE is unsupported, zero WebViews are created so cookies
 *   can never be shared across accounts.
 * - Up to [MAX_ACTIVE_WEBVIEWS] instances stay alive in memory (LRU) while switching tabs.
 * - WebViewCompat.setProfile is always called BEFORE loadUrl or cookie/storage access.
 */
class WebViewSessionManager(private val appContext: Context) {

    // accessOrder = true implements LRU ordering naturally.
    private val pool = LinkedHashMap<Long, ManagedWebView>(MAX_ACTIVE_WEBVIEWS, 0.75f, true)

    private var activityContext: Context? = null

    private val _snapshot = MutableStateFlow(SessionPoolSnapshot())
    val snapshot: StateFlow<SessionPoolSnapshot> = _snapshot.asStateFlow()

    var onUrlChanged: ((accountId: Long, url: String) -> Unit)? = null
    var onFileChooserRequested: ((ValueCallback<Array<Uri>>, WebChromeClient.FileChooserParams?) -> Boolean)? = null
    var onDownloadEvent: ((DownloadEvent) -> Unit)? = null

    private fun checkMultiProfileSupported(): Boolean {
        return runCatching {
            WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)
        }.getOrDefault(false)
    }

    fun attachActivity(context: Context) {
        activityContext = context
        pool.values.forEach { it.contextWrapper.baseContext = context }
    }

    fun detachActivity() {
        activityContext = null
        pool.values.forEach { it.contextWrapper.baseContext = appContext }
    }

    fun refreshCapabilityStatus() {
        val supported = checkMultiProfileSupported()
        val pkg = runCatching {
            WebViewCompat.getCurrentWebViewPackage(appContext)
        }.getOrNull()
        _snapshot.update {
            it.copy(
                isMultiProfileSupported = supported,
                webViewVersion = pkg?.versionName,
                webViewPackageName = pkg?.packageName,
            )
        }
    }

    fun getOrCreateWebView(
        accountId: Long,
        profileName: String,
        initialUrl: String,
        protectedAccountIds: Set<Long> = emptySet(),
    ): WebViewAcquireResult {
        if (!checkMultiProfileSupported()) {
            return WebViewAcquireResult(webView = null, evictedAccountId = null)
        }

        pool[accountId]?.let { existing ->
            publishActiveIds()
            return WebViewAcquireResult(webView = existing.webView, evictedAccountId = null)
        }

        var evictedId: Long? = null
        if (pool.size >= MAX_ACTIVE_WEBVIEWS) {
            val evictCandidate = pool.entries.firstOrNull { !protectedAccountIds.contains(it.key) }
                ?: pool.entries.firstOrNull()
            if (evictCandidate != null) {
                evictedId = evictCandidate.key
                destroyWebViewInstance(evictCandidate.value.webView)
                pool.remove(evictedId)
            }
        }

        val wrapper = MutableContextWrapper(activityContext ?: appContext)
        val webView = createIsolatedWebView(
            contextWrapper = wrapper,
            accountId = accountId,
            profileName = profileName,
            initialUrl = initialUrl,
        ) ?: return WebViewAcquireResult(webView = null, evictedAccountId = evictedId)

        pool[accountId] = ManagedWebView(
            accountId = accountId,
            profileName = profileName,
            contextWrapper = wrapper,
            webView = webView,
        )

        updatePageState(accountId) {
            it.copy(
                currentUrl = initialUrl,
                isLoading = true,
                progress = 10,
                errorKind = null,
                errorDetail = null,
            )
        }
        publishActiveIds()

        webView.loadUrl(initialUrl)
        return WebViewAcquireResult(webView = webView, evictedAccountId = evictedId)
    }

    fun reload(accountId: Long, fallbackUrl: String) {
        val managed = pool[accountId]
        if (managed != null) {
            updatePageState(accountId) { it.copy(errorKind = null, errorDetail = null, isLoading = true) }
            val current = managed.webView.url
            if (current.isNullOrBlank()) {
                managed.webView.loadUrl(fallbackUrl)
            } else {
                managed.webView.reload()
            }
        }
    }

    fun recreateAfterRendererCrash(
        accountId: Long,
        profileName: String,
        targetUrl: String,
    ): WebViewAcquireResult {
        pool.remove(accountId)?.let { destroyWebViewInstance(it.webView) }
        publishActiveIds()
        return getOrCreateWebView(accountId, profileName, targetUrl)
    }

    fun goBack(accountId: Long): Boolean {
        val wv = pool[accountId]?.webView ?: return false
        return if (wv.canGoBack()) {
            wv.goBack()
            true
        } else {
            false
        }
    }

    fun goForward(accountId: Long) {
        val wv = pool[accountId]?.webView ?: return
        if (wv.canGoForward()) {
            wv.goForward()
        }
    }

    fun goHome(accountId: Long, homeUrl: String) {
        val wv = pool[accountId]?.webView ?: return
        updatePageState(accountId) { it.copy(errorKind = null, errorDetail = null, isLoading = true) }
        wv.loadUrl(homeUrl)
    }

    /**
     * Loads a validated login/magic link directly inside the given account's isolated profile.
     */
    fun loadUrlInAccount(accountId: Long, profileName: String, url: String) {
        val managed = pool[accountId]
        if (managed != null) {
            updatePageState(accountId) {
                it.copy(
                    currentUrl = url,
                    errorKind = null,
                    errorDetail = null,
                    isLoading = true,
                    progress = 10,
                )
            }
            managed.webView.loadUrl(url)
        } else {
            getOrCreateWebView(accountId, profileName, url)
        }
    }

    /**
     * Hibernates an account by closing and destroying its in-memory WebView instance while
     * leaving its ProfileStore cookies, storage, and login session completely intact.
     */
    fun hibernateAccount(accountId: Long) {
        pool.remove(accountId)?.let { managed ->
            destroyWebViewInstance(managed.webView)
        }
        publishActiveIds()
    }

    /**
     * Reads document.body.innerText locally via evaluateJavascript strictly when the WebView
     * is currently on muse.ai. Never sends any data anywhere.
     */
    fun readMusePageText(accountId: Long, onResult: (isMuseDomain: Boolean, text: String?) -> Unit) {
        val wv = pool[accountId]?.webView
        if (wv == null) {
            onResult(false, null)
            return
        }
        val currentUrl = wv.url
        if (!MuseUsageParser.isMusePageUrl(currentUrl)) {
            onResult(false, null)
            return
        }
        wv.evaluateJavascript(
            "(function(){ return (document.body && document.body.innerText) ? document.body.innerText : ''; })();",
        ) { rawJson ->
            val decoded = runCatching {
                if (rawJson.isNullOrBlank() || rawJson == "null") null
                else JSONTokener(rawJson).nextValue() as? String
            }.getOrNull()
            onResult(true, decoded)
        }
    }

    /**
     * Best-effort local JS navigation trying to open Settings > General > Usage on muse.ai.
     * Reports autoNavigated=false if the exact menu items aren't found so the UI prompts the
     * user to open it manually and press "Baca".
     */
    fun tryNavigateMuseUsage(accountId: Long, onResult: (isMuseDomain: Boolean, foundUsageView: Boolean) -> Unit) {
        val wv = pool[accountId]?.webView
        if (wv == null) {
            onResult(false, false)
            return
        }
        if (!MuseUsageParser.isMusePageUrl(wv.url)) {
            onResult(false, false)
            return
        }

        val script = """
            (function() {
              function clickByLabels(labels) {
                var nodes = document.querySelectorAll('a, button, [role="tab"], [role="menuitem"], [role="button"], li');
                for (var i = 0; i < nodes.length; i++) {
                  var el = nodes[i];
                  var txt = (el.innerText || el.textContent || el.getAttribute('aria-label') || '').trim().toLowerCase();
                  if (!txt || txt.length > 40) continue;
                  for (var j = 0; j < labels.length; j++) {
                    if (txt === labels[j]) {
                      el.click();
                      return true;
                    }
                  }
                }
                return false;
              }
              var body = (document.body && document.body.innerText ? document.body.innerText : '').toLowerCase();
              var hasUsageNow = (body.indexOf('usage') !== -1 || body.indexOf('terpakai') !== -1) && body.indexOf('%') !== -1;
              if (hasUsageNow) return 'ALREADY_VISIBLE';
              if (clickByLabels(['usage', 'penggunaan'])) return 'CLICKED_USAGE';
              if (clickByLabels(['general', 'umum'])) return 'CLICKED_STEP';
              if (clickByLabels(['settings', 'pengaturan', 'account settings'])) return 'CLICKED_STEP';
              return 'NOT_FOUND';
            })();
        """.trimIndent()

        wv.evaluateJavascript(script) { raw ->
            val status = runCatching {
                if (raw.isNullOrBlank() || raw == "null") "NOT_FOUND"
                else JSONTokener(raw).nextValue() as? String ?: "NOT_FOUND"
            }.getOrDefault("NOT_FOUND")
            val found = status == "ALREADY_VISIBLE" || status == "CLICKED_USAGE"
            onResult(true, found)
        }
    }

    /**
     * Wipes cookies, web storage, cache, and history for the given account profile,
     * destroys its active WebView, and deletes the ProfileStore profile.
     */
    suspend fun clearAndDeleteProfile(
        accountId: Long,
        profileName: String,
        reloadAfterUrl: String? = null,
    ): ProfileCleanupResult {
        if (!checkMultiProfileSupported()) {
            pool.remove(accountId)?.let { destroyWebViewInstance(it.webView) }
            removePageState(accountId)
            publishActiveIds()
            return ProfileCleanupResult.UNSUPPORTED
        }

        // First wipe cookies & storage inside the target profile only.
        runCatching {
            val profile = ProfileStore.getInstance().getOrCreateProfile(profileName)
            suspendCancellableCoroutine<Unit> { continuation ->
                profile.cookieManager.removeAllCookies {
                    profile.cookieManager.flush()
                    if (continuation.isActive) continuation.resume(Unit)
                }
            }
            profile.webStorage.deleteAllData()
        }.onFailure { err ->
            Log.w(TAG, "Gagal membersihkan cookie/storage profil $profileName", err)
        }

        // Clear and destroy any active WebView referencing this profile.
        pool.remove(accountId)?.let { managed ->
            runCatching {
                managed.webView.stopLoading()
                managed.webView.clearCache(true)
                managed.webView.clearHistory()
                managed.webView.clearFormData()
            }
            destroyWebViewInstance(managed.webView)
        }

        val deleted = runCatching {
            ProfileStore.getInstance().deleteProfile(profileName)
        }.onFailure { err ->
            Log.w(TAG, "deleteProfile gagal untuk $profileName", err)
        }.getOrDefault(false)

        removePageState(accountId)
        publishActiveIds()

        if (reloadAfterUrl != null) {
            // Re-open fresh isolated profile on the app login page after logout.
            getOrCreateWebView(accountId, profileName, reloadAfterUrl)
        }

        return if (deleted) ProfileCleanupResult.FULLY_DELETED else ProfileCleanupResult.DATA_CLEARED_ONLY
    }

    fun destroyAll() {
        pool.values.forEach { destroyWebViewInstance(it.webView) }
        pool.clear()
        publishActiveIds()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createIsolatedWebView(
        contextWrapper: MutableContextWrapper,
        accountId: Long,
        profileName: String,
        initialUrl: String,
    ): WebView? {
        return runCatching {
            val webView = WebView(contextWrapper)
            // CRITICAL: assign the isolated profile BEFORE any navigation or storage access.
            val profileStore = ProfileStore.getInstance()
            val profile = profileStore.getOrCreateProfile(profileName)
            WebViewCompat.setProfile(webView, profile.name)

            profile.cookieManager.setAcceptCookie(true)
            profile.cookieManager.setAcceptThirdPartyCookies(webView, true)

            webView.setBackgroundColor(Color.parseColor("#262A33"))
            webView.layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )

            webView.settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                javaScriptCanOpenWindowsAutomatically = false
                setSupportMultipleWindows(false)
                allowFileAccess = false
                allowContentAccess = true
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                loadWithOverviewMode = true
                useWideViewPort = true
                setSupportZoom(true)
                builtInZoomControls = true
                displayZoomControls = false
                mediaPlaybackRequiresUserGesture = true
                cacheMode = WebSettings.LOAD_DEFAULT
                if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
                    WebSettingsCompat.setAlgorithmicDarkeningAllowed(this, true)
                }
                // Remove "; wv" token so standard web apps render reliably without OAuth user-agent quirks.
                if (!userAgentString.isNullOrBlank()) {
                    userAgentString = userAgentString.replace("; wv", "")
                }
            }

            webView.webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                    updatePageState(accountId) {
                        it.copy(
                            progress = newProgress,
                            isLoading = newProgress < 100,
                            canGoBack = view?.canGoBack() ?: it.canGoBack,
                            canGoForward = view?.canGoForward() ?: it.canGoForward,
                        )
                    }
                }

                override fun onReceivedTitle(view: WebView?, title: String?) {
                    updatePageState(accountId) {
                        it.copy(pageTitle = title.orEmpty())
                    }
                }

                override fun onShowFileChooser(
                    webView: WebView?,
                    filePathCallback: ValueCallback<Array<Uri>>?,
                    fileChooserParams: FileChooserParams?,
                ): Boolean {
                    if (filePathCallback == null) return false
                    val handler = onFileChooserRequested
                    if (handler == null) {
                        filePathCallback.onReceiveValue(null)
                        return false
                    }
                    return handler.invoke(filePathCallback, fileChooserParams)
                }
            }

            // Route downloads to Android's Download folder using ONLY this account's profile cookies.
            webView.setDownloadListener { url, userAgent, contentDisposition, mimetype, _ ->
                val safeUrl = url?.trim().orEmpty()
                if (!safeUrl.startsWith("https://", ignoreCase = true)) {
                    onDownloadEvent?.invoke(DownloadEvent.Unsupported)
                    return@setDownloadListener
                }
                val fileName = sanitizeFileName(URLUtil.guessFileName(safeUrl, contentDisposition, mimetype))
                runCatching {
                    val request = DownloadManager.Request(Uri.parse(safeUrl)).apply {
                        if (!mimetype.isNullOrBlank()) {
                            setMimeType(mimetype)
                        }
                        val isolatedCookie = runCatching {
                            ProfileStore.getInstance().getOrCreateProfile(profileName).cookieManager.getCookie(safeUrl)
                        }.getOrNull()
                        if (!isolatedCookie.isNullOrBlank()) {
                            addRequestHeader("Cookie", isolatedCookie)
                        }
                        if (!userAgent.isNullOrBlank()) {
                            addRequestHeader("User-Agent", userAgent)
                        }
                        setTitle(fileName)
                        setDescription(appContext.getString(R.string.app_name))
                        setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                        setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
                    }
                    val dm = appContext.getSystemService(DownloadManager::class.java)
                    if (dm != null) {
                        dm.enqueue(request)
                        onDownloadEvent?.invoke(DownloadEvent.Started(fileName))
                    } else {
                        onDownloadEvent?.invoke(DownloadEvent.Failed(fileName))
                    }
                }.onFailure { err ->
                    Log.e(TAG, "Gagal memulai unduhan untuk $fileName", err)
                    onDownloadEvent?.invoke(DownloadEvent.Failed(fileName))
                }
            }

            webView.webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView?,
                    request: WebResourceRequest?,
                ): Boolean {
                    val uri: Uri = request?.url ?: return true
                    val scheme = uri.scheme?.lowercase().orEmpty()
                    // Permit HTTPS navigation strictly inside the same isolated profile.
                    if (scheme == "https") return false
                    // Block cleartext HTTP or unknown schemes from loading inside the session.
                    return true
                }

                override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                    val safeUrl = url ?: initialUrl
                    updatePageState(accountId) {
                        it.copy(
                            currentUrl = safeUrl,
                            isLoading = true,
                            errorKind = null,
                            errorDetail = null,
                            canGoBack = view?.canGoBack() ?: false,
                            canGoForward = view?.canGoForward() ?: false,
                        )
                    }
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    val resolvedUrl = url ?: initialUrl
                    updatePageState(accountId) {
                        it.copy(
                            currentUrl = resolvedUrl,
                            isLoading = false,
                            progress = 100,
                            canGoBack = view?.canGoBack() ?: false,
                            canGoForward = view?.canGoForward() ?: false,
                        )
                    }
                    onUrlChanged?.invoke(accountId, resolvedUrl)
                }

                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?,
                ) {
                    if (request?.isForMainFrame == true) {
                        val desc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                            error?.description?.toString()
                        } else {
                            null
                        }
                        updatePageState(accountId) {
                            it.copy(
                                isLoading = false,
                                errorKind = WebViewErrorKind.LOAD_FAILED,
                                errorDetail = desc,
                            )
                        }
                    }
                }

                override fun onReceivedSslError(
                    view: WebView?,
                    handler: SslErrorHandler?,
                    error: SslError?,
                ) {
                    // Never bypass TLS certificate errors.
                    handler?.cancel()
                    updatePageState(accountId) {
                        it.copy(
                            isLoading = false,
                            errorKind = WebViewErrorKind.SSL_BLOCKED,
                            errorDetail = error?.url,
                        )
                    }
                }

                override fun onRenderProcessGone(
                    view: WebView?,
                    detail: RenderProcessGoneDetail?,
                ): Boolean {
                    Log.w(TAG, "Render process gone for accountId=$accountId")
                    pool.remove(accountId)
                    runCatching {
                        (view?.parent as? ViewGroup)?.removeView(view)
                        view?.destroy()
                    }
                    updatePageState(accountId) {
                        it.copy(
                            isLoading = false,
                            errorKind = WebViewErrorKind.RENDERER_GONE,
                            errorDetail = null,
                        )
                    }
                    publishActiveIds()
                    return true
                }
            }

            webView
        }.onFailure { err ->
            Log.e(TAG, "Gagal membuat WebView terisolasi untuk profil $profileName", err)
        }.getOrNull()
    }

    private fun destroyWebViewInstance(webView: WebView) {
        runCatching {
            (webView.parent as? ViewGroup)?.removeView(webView)
            webView.stopLoading()
            webView.loadUrl("about:blank")
            webView.onPause()
            webView.removeAllViews()
            webView.destroy()
        }
    }

    private fun updatePageState(
        accountId: Long,
        transform: (WebViewPageState) -> WebViewPageState,
    ) {
        _snapshot.update { state ->
            val current = state.pageStates[accountId] ?: WebViewPageState()
            val updated = state.pageStates.toMutableMap().apply {
                put(accountId, transform(current))
            }
            state.copy(pageStates = updated)
        }
    }

    private fun removePageState(accountId: Long) {
        _snapshot.update { state ->
            val updated = state.pageStates.toMutableMap().apply { remove(accountId) }
            state.copy(pageStates = updated)
        }
    }

    private fun publishActiveIds() {
        _snapshot.update { state ->
            state.copy(activeAccountIds = pool.keys.toSet())
        }
    }

    private fun sanitizeFileName(raw: String): String {
        val cleaned = raw
            .replace('/', '_')
            .replace('\\', '_')
            .replace("..", "_")
            .trim()
        return cleaned.ifBlank { "unduhan_${System.currentTimeMillis()}" }
    }

    private data class ManagedWebView(
        val accountId: Long,
        val profileName: String,
        val contextWrapper: MutableContextWrapper,
        val webView: WebView,
    )

    companion object {
        const val MAX_ACTIVE_WEBVIEWS = 4
        private const val TAG = "WebViewSessionManager"
    }
}
