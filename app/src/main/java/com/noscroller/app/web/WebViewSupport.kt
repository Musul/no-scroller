package com.noscroller.app.web

import android.annotation.SuppressLint
import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Message
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.doOnLayout
import androidx.webkit.UserAgentMetadata
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import com.noscroller.app.BuildConfig
import com.noscroller.app.data.Account
import com.noscroller.app.data.SavedCredentials
import com.noscroller.app.data.SocialNetwork
import org.json.JSONObject

interface UrlPolicy {
    fun allow(url: String): Boolean
}

object AllowAllPolicy : UrlPolicy {
    override fun allow(url: String): Boolean =
        url.startsWith("https://") || url.startsWith("http://") || url == "about:blank"
}

/**
 * Allows only the single post being viewed. The feed, profiles and home pages are blocked,
 * while likes, comments and other XHR interactions keep working inside the post.
 */
class SinglePostPolicy(sourceUrl: String) : UrlPolicy {
    private val network = SessionManager.networkFromUrl(sourceUrl)
    private val uri = runCatching { Uri.parse(sourceUrl) }.getOrNull()
    private val host = uri?.host?.lowercase().orEmpty()
    private val path = uri?.path.orEmpty()
    private val query = uri?.query.orEmpty()

    private val xStatusId = Regex("/(?:i/)?(?:web/)?status(?:es)?/(\\d+)").find(path)?.groupValues?.getOrNull(1)
    private val tiktokId = Regex("/video/(\\d+)").find(path)?.groupValues?.getOrNull(1)
        ?: Regex("(\\d{15,25})").find(path)?.groupValues?.getOrNull(1)
    private val instagramCode = Regex("/(?:p|reel|tv)/([A-Za-z0-9_-]+)").find(path)?.groupValues?.getOrNull(1)
    private val facebookId = Regex("/(?:reel|videos)/(\\d+)").find(path)?.groupValues?.getOrNull(1)
        ?: Regex("(?:^|[?&])v=(\\d+)").find(query)?.groupValues?.getOrNull(1)
        ?: Regex("(?:^|[?&])(?:fbid|story_fbid)=(\\d+)").find(query)?.groupValues?.getOrNull(1)
    private val facebookSharePost = path.contains("/share/p/") || path.contains("/share/v/")

    override fun allow(url: String): Boolean {
        if (url == "about:blank") return true
        val candidate = runCatching { Uri.parse(url) }.getOrNull() ?: return false
        val scheme = candidate.scheme?.lowercase()
        if (scheme != "https" && scheme != "http") return false
        val candidateHost = candidate.host?.lowercase().orEmpty()
        val candidatePath = candidate.path.orEmpty()
        val candidateQuery = candidate.query.orEmpty()

        // WhatsApp click-to-chat pages (`/message/<code>`) resolve to a
        // `whatsapp://send` deep link in their own JavaScript. Let the page
        // load so the app link handler can launch WhatsApp; otherwise the
        // single-post policy would block the tap and nothing would happen.
        if (candidateHost == "api.whatsapp.com" || candidateHost == "web.whatsapp.com") {
            return true
        }

        return when (network) {
            SocialNetwork.X -> {
                val isEmbed = candidateHost == "platform.twitter.com" &&
                    candidatePath.startsWith("/embed/Tweet.html")
                val isStatus = candidateHost == "x.com" || candidateHost.endsWith(".x.com") ||
                    candidateHost == "twitter.com" || candidateHost.endsWith(".twitter.com")
                isEmbed || (isStatus && xStatusId != null && candidatePath.contains("/status/$xStatusId"))
            }
            SocialNetwork.TIKTOK -> {
                val isEmbed = hostMatches(candidateHost, "tiktok.com") &&
                    candidatePath.startsWith("/embed/v2/") &&
                    (tiktokId == null || candidatePath.contains(tiktokId))
                val isVideo = hostMatches(candidateHost, "tiktok.com") &&
                    (candidatePath.contains("/video/") || candidatePath.contains("/photo/")) &&
                    (tiktokId == null || candidatePath.contains(tiktokId))
                isEmbed || isVideo
            }
            SocialNetwork.INSTAGRAM -> {
                if (!hostMatches(candidateHost, "instagram.com")) return false
                val isEmbed = candidatePath.startsWith("/embed/") ||
                    candidatePath.contains("/embed/captioned")
                val isPost = instagramCode != null && (
                    candidatePath.startsWith("/p/$instagramCode") ||
                        candidatePath.startsWith("/reel/$instagramCode") ||
                        candidatePath.startsWith("/tv/$instagramCode")
                    )
                isEmbed || isPost
            }
            SocialNetwork.FACEBOOK -> {
                if (!hostMatches(candidateHost, "facebook.com") && candidateHost != "fb.watch") return false
                val isPlugin = candidatePath.startsWith("/plugins/video.php")
                val isReel = facebookId != null &&
                    (candidatePath.contains("/reel/$facebookId") || candidatePath.contains("/videos/$facebookId"))
                val isWatch = facebookId != null &&
                    (candidatePath.startsWith("/watch") || candidateQuery.contains("v=$facebookId"))
                val isPhoto = facebookId != null && (
                    candidatePath.contains("/photo") ||
                        candidatePath.contains("/photos/") ||
                        candidatePath.contains("/permalink.php") ||
                        candidateQuery.contains("fbid=$facebookId") ||
                        candidateQuery.contains("story_fbid=$facebookId")
                    )
                // facebook.com/share/… links redirect to the canonical post.
                val isSharePost = facebookSharePost && (
                    candidatePath.contains("/photo") ||
                        candidatePath.contains("/photos/") ||
                        candidatePath.contains("/permalink.php") ||
                        candidatePath.contains("/reel/") ||
                        candidatePath.contains("/videos/") ||
                        candidatePath.startsWith("/watch")
                    )
                isPlugin || isReel || isWatch || isPhoto || isSharePost
            }
            null -> {
                host.isNotEmpty() && candidateHost == host && candidatePath == path
            }
        }
    }

    private fun hostMatches(candidate: String, base: String): Boolean =
        candidate == base || candidate.endsWith(".$base")
}

fun configureWebView(
    webView: WebView,
    account: Account?,
    desktopMode: Boolean,
    tracking: ((String) -> Unit)? = null,
    policy: UrlPolicy = AllowAllPolicy,
    onPageStarted: (String) -> Unit = {},
    onPageFinished: (String) -> Unit = {},
    onBlocked: (String) -> Unit = {},
    onError: (String) -> Unit = {},
    onProgress: (Int) -> Unit = {},
    onTitle: (String) -> Unit = {},
) {
    if (BuildConfig.DEBUG) {
        WebView.setWebContentsDebuggingEnabled(true)
    }

    // Compose's AndroidView defaults to WRAP_CONTENT. With WRAP_CONTENT, WebView
    // reports 0px for dynamic viewport units (100dvh/100svh), which collapses
    // modern login pages such as X and TikTok into a blank screen.
    webView.layoutParams = ViewGroup.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.MATCH_PARENT,
    )

    SessionManager.applyProfile(webView, account)

    @SuppressLint("SetJavaScriptEnabled")
    val settings = webView.settings
    settings.javaScriptEnabled = true
    settings.domStorageEnabled = true
    settings.databaseEnabled = true
    settings.loadsImagesAutomatically = true
    settings.mediaPlaybackRequiresUserGesture = false
    settings.javaScriptCanOpenWindowsAutomatically = true
    settings.setSupportMultipleWindows(true)
    settings.useWideViewPort = true
    settings.loadWithOverviewMode = true
    settings.builtInZoomControls = false
    settings.displayZoomControls = false
    settings.setSupportZoom(false)
    settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
    settings.allowFileAccess = false
    settings.allowContentAccess = false
    settings.cacheMode = WebSettings.LOAD_DEFAULT
    applyChromeIdentity(settings, desktopMode)
    if (WebViewFeature.isFeatureSupported(WebViewFeature.SAFE_BROWSING_ENABLE)) {
        runCatching { WebSettingsCompat.setSafeBrowsingEnabled(settings, true) }
    }

    webView.setBackgroundColor(Color.TRANSPARENT)
    webView.isHorizontalScrollBarEnabled = false
    webView.overScrollMode = android.view.View.OVER_SCROLL_NEVER
    val cookieManager = SessionManager.cookieManager(account)
    cookieManager.setAcceptCookie(true)
    cookieManager.setAcceptThirdPartyCookies(webView, true)
    if (BuildConfig.DEBUG) {
        Log.d(
            "NoScroller",
            "WebView cookies: profile=${SessionManager.profilesSupported()} " +
                "3pc=${cookieManager.acceptThirdPartyCookies(webView)}",
        )
    }

    if (tracking != null) {
        webView.addJavascriptInterface(
            ActivityBridge { tracking("js") },
            "NoScroller",
        )
    }

    webView.webViewClient = SocialWebViewClient(
        policy = policy,
        onPageStarted = onPageStarted,
        onPageFinished = { url ->
            onPageFinished(url)
            if (tracking != null) injectTracking(webView)
        },
        onBlocked = onBlocked,
        onError = onError,
    )

    webView.webChromeClient = SocialChromeClient(
        account = account,
        desktopMode = desktopMode,
        onProgress = onProgress,
        onTitle = onTitle,
        onBlocked = onBlocked,
    )
}

fun WebView.dismissChromeOverlays() {
    (webChromeClient as? SocialChromeClient)?.dismissOverlays()
}

private class ActivityBridge(private val onActivity: () -> Unit) {
    @android.webkit.JavascriptInterface
    fun activity(kind: String) {
        onActivity()
    }
}

private class SocialWebViewClient(
    private val policy: UrlPolicy,
    private val onPageStarted: (String) -> Unit,
    private val onPageFinished: (String) -> Unit,
    private val onBlocked: (String) -> Unit,
    private val onError: (String) -> Unit,
) : WebViewClient() {
    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
        val url = request.url.toString()
        // App links must get a chance before the single-post policy blocks them:
        // wa.me / api.whatsapp.com, whatsapp://, tg://, mailto:, intent://, etc.
        if (ExternalLinks.handle(view.context, view, request.url, request.hasGesture())) {
            return true
        }
        if (policy.allow(url)) return false
        onBlocked(url)
        return true
    }

    override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
        super.onPageStarted(view, url, favicon)
        onPageStarted(url)
    }

    override fun onPageFinished(view: WebView, url: String) {
        super.onPageFinished(view, url)
        onPageFinished(url)
    }

    override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
        super.onReceivedError(view, request, error)
        if (request.isForMainFrame) {
            onError(error.description?.toString().orEmpty())
        }
    }

    override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: android.net.http.SslError) {
        handler.cancel()
    }

    override fun onRenderProcessGone(view: WebView, detail: android.webkit.RenderProcessGoneDetail): Boolean {
        onError("WebView renderer stopped")
        return true
    }
}

private class SocialChromeClient(
    private val account: Account?,
    private val desktopMode: Boolean,
    private val onProgress: (Int) -> Unit,
    private val onTitle: (String) -> Unit,
    private val onBlocked: (String) -> Unit,
) : WebChromeClient() {
    private val popups = mutableMapOf<WebView, Dialog>()
    private var customView: View? = null
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null
    private var customViewDialog: Dialog? = null

    override fun onProgressChanged(view: WebView, newProgress: Int) {
        onProgress(newProgress)
    }

    override fun onReceivedTitle(view: WebView, title: String?) {
        if (!title.isNullOrBlank()) onTitle(title)
    }

    override fun onPermissionRequest(request: PermissionRequest) {
        request.deny()
    }

    override fun onGeolocationPermissionsShowPrompt(origin: String, callback: GeolocationPermissions.Callback) {
        callback.invoke(origin, false, false)
    }

    override fun onCreateWindow(
        view: WebView,
        isDialog: Boolean,
        isUserGesture: Boolean,
        resultMsg: Message,
    ): Boolean {
        val context = view.context
        val popup = WebView(context)
        copySettings(popup)
        SessionManager.applyProfile(popup, account)

        popup.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val handled = ExternalLinks.handle(
                    view.context,
                    view,
                    request.url,
                    request.hasGesture(),
                )
                if (handled) {
                    // If the hand-off launched another app, the popup stays
                    // blank. Close it once we know no page was loaded.
                    view.postDelayed({
                        val current = view.url.orEmpty()
                        if (current.isBlank() || current == "about:blank") {
                            popups[popup]?.dismiss()
                        }
                    }, 700)
                }
                return handled
            }

            override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: android.net.http.SslError) {
                handler.cancel()
            }
        }
        popup.webChromeClient = this

        val container = FrameLayout(context)
        container.addView(
            popup,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )

        val close = TextView(context).apply {
            text = "✕"
            textSize = 22f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.argb(210, 20, 24, 26))
            }
            setOnClickListener {
                popups[popup]?.dismiss()
            }
        }
        val size = (42 * context.resources.displayMetrics.density).toInt()
        val margin = (14 * context.resources.displayMetrics.density).toInt()
        container.addView(
            close,
            FrameLayout.LayoutParams(size, size, Gravity.TOP or Gravity.END).apply {
                topMargin = margin
                marginEnd = margin
            },
        )

        val dialog = Dialog(context).apply {
            setContentView(container)
            setOnDismissListener {
                popups.remove(popup)
                runCatching { popup.destroy() }
            }
            window?.setLayout(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
        }
        popups[popup] = dialog
        (resultMsg.obj as? WebView.WebViewTransport)?.webView = popup
        resultMsg.sendToTarget()
        dialog.show()
        return true
    }

    override fun onCloseWindow(window: WebView) {
        popups.remove(window)?.dismiss()
    }

    override fun onShowCustomView(view: View, callback: WebChromeClient.CustomViewCallback) {
        if (customView != null) {
            callback.onCustomViewHidden()
            return
        }
        customView = view
        customViewCallback = callback

        val context = view.context
        val container = FrameLayout(context).apply { setBackgroundColor(Color.BLACK) }
        container.addView(
            view,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )

        val close = TextView(context).apply {
            text = "✕"
            textSize = 22f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.argb(210, 20, 24, 26))
            }
            setOnClickListener { dismissCustomView(notifyPage = true) }
        }
        val size = (42 * context.resources.displayMetrics.density).toInt()
        val margin = (14 * context.resources.displayMetrics.density).toInt()
        container.addView(
            close,
            FrameLayout.LayoutParams(size, size, Gravity.TOP or Gravity.END).apply {
                topMargin = margin
                marginEnd = margin
            },
        )

        val dialog = Dialog(context, android.R.style.Theme_Black_NoTitleBar_Fullscreen).apply {
            setContentView(container)
            setOnDismissListener { dismissCustomView(notifyPage = false) }
            window?.setLayout(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
        }
        customViewDialog = dialog
        dialog.show()

        dialog.window?.let { window ->
            WindowCompat.getInsetsController(window, container).apply {
                systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                hide(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    override fun onHideCustomView() {
        dismissCustomView(notifyPage = false)
    }

    fun dismissOverlays() {
        popups.values.toList().forEach { runCatching { it.dismiss() } }
        popups.clear()
        dismissCustomView(notifyPage = false)
    }

    private fun dismissCustomView(notifyPage: Boolean) {
        val dialog = customViewDialog ?: return
        customViewDialog = null
        val callback = customViewCallback
        customViewCallback = null
        val view = customView
        customView = null
        dialog.window?.let { window ->
            WindowCompat.getInsetsController(window, view ?: window.decorView)
                .show(WindowInsetsCompat.Type.systemBars())
        }
        dialog.setOnDismissListener(null)
        runCatching { dialog.dismiss() }
        if (view != null) {
            (view.parent as? ViewGroup)?.removeView(view)
        }
        if (notifyPage) callback?.onCustomViewHidden()
    }

    private fun copySettings(target: WebView) {
        val settings = target.settings
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.databaseEnabled = true
        settings.mediaPlaybackRequiresUserGesture = false
        settings.javaScriptCanOpenWindowsAutomatically = true
        settings.setSupportMultipleWindows(true)
        settings.useWideViewPort = true
        settings.loadWithOverviewMode = true
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        applyChromeIdentity(settings, desktopMode)
        val cookieManager = SessionManager.cookieManager(account)
        cookieManager.setAcceptCookie(true)
        cookieManager.setAcceptThirdPartyCookies(target, true)
        target.setBackgroundColor(Color.BLACK)
    }
}

/**
 * A WebView loaded before its first layout pass can keep a zero-width viewport,
 * which makes some sites render a blank page. Load only after a non-zero layout.
 */
fun WebView.loadAfterLayout(url: String) {
    doOnLayout {
        loadUrl(url)
    }
}

/**
 * Instagram and other Meta properties reject logins when the WebView identifies
 * itself as "Android WebView" in the User-Agent client hints, even if the legacy
 * User-Agent string has been cleaned. Keep the UA string and the client hints
 * consistent with a regular mobile Chrome build.
 */
private fun applyChromeIdentity(settings: WebSettings, desktopMode: Boolean) {
    val fullVersion = webViewChromeVersion(settings)
    val major = fullVersion.substringBefore('.')
    val model = Build.MODEL.orEmpty().replace(Regex("[;()]"), " ").trim().ifBlank { "Android" }
    val androidVersion = Build.VERSION.RELEASE.orEmpty().ifBlank { "14" }

    settings.userAgentString = if (desktopMode) {
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/$major.0.0.0 Safari/537.36"
    } else {
        "Mozilla/5.0 (Linux; Android $androidVersion; $model) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/$major.0.0.0 Mobile Safari/537.36"
    }

    if (!WebViewFeature.isFeatureSupported(WebViewFeature.USER_AGENT_METADATA)) return
    runCatching {
        val brands = listOf(
            UserAgentMetadata.BrandVersion.Builder()
                .setBrand("Chromium")
                .setMajorVersion(major)
                .setFullVersion(fullVersion)
                .build(),
            UserAgentMetadata.BrandVersion.Builder()
                .setBrand("Not.A/Brand")
                .setMajorVersion("24")
                .setFullVersion("24.0.0.0")
                .build(),
            UserAgentMetadata.BrandVersion.Builder()
                .setBrand("Google Chrome")
                .setMajorVersion(major)
                .setFullVersion(fullVersion)
                .build(),
        )
        val metadata = if (desktopMode) {
            UserAgentMetadata.Builder()
                .setBrandVersionList(brands)
                .setFullVersion(fullVersion)
                .setPlatform("Windows")
                .setPlatformVersion("10.0.0")
                .setArchitecture("x86")
                .setModel("")
                .setMobile(false)
                .setBitness(64)
                .setWow64(false)
                .build()
        } else {
            UserAgentMetadata.Builder()
                .setBrandVersionList(brands)
                .setFullVersion(fullVersion)
                .setPlatform("Android")
                .setPlatformVersion(androidVersion)
                .setArchitecture(chromeArchitecture())
                .setModel(Build.MODEL.orEmpty())
                .setMobile(true)
                .setBitness(if (Build.SUPPORTED_64_BIT_ABIS.isNotEmpty()) 64 else 32)
                .setWow64(false)
                .build()
        }
        WebSettingsCompat.setUserAgentMetadata(settings, metadata)
    }
}

private fun chromeArchitecture(): String = when {
    Build.SUPPORTED_ABIS.any { it == "arm64-v8a" } -> "arm64"
    Build.SUPPORTED_ABIS.any { it == "armeabi-v7a" } -> "arm"
    Build.SUPPORTED_ABIS.any { it == "x86_64" } -> "x86"
    Build.SUPPORTED_ABIS.any { it == "x86" } -> "x86"
    else -> ""
}

private fun webViewChromeVersion(settings: WebSettings): String {
    val default = runCatching { settings.userAgentString }.getOrNull().orEmpty()
    return Regex("Chrome/([0-9][0-9.]+)").find(default)?.groupValues?.getOrNull(1)
        ?: "158.0.0.0"
}

fun mobileUserAgent(context: Context): String {
    val default = runCatching { WebSettings.getDefaultUserAgent(context) }.getOrNull().orEmpty()
    val fullVersion = Regex("Chrome/([0-9][0-9.]+)").find(default)?.groupValues?.getOrNull(1)
        ?: "158.0.0.0"
    val major = fullVersion.substringBefore('.')
    val model = Build.MODEL.orEmpty().replace(Regex("[;()]"), " ").trim().ifBlank { "Android" }
    val androidVersion = Build.VERSION.RELEASE.orEmpty().ifBlank { "14" }
    return "Mozilla/5.0 (Linux; Android $androidVersion; $model) AppleWebKit/537.36 " +
        "(KHTML, like Gecko) Chrome/$major.0.0.0 Mobile Safari/537.36"
}

fun injectTracking(webView: WebView) {
    webView.evaluateJavascript(TRACKING_JS, null)
}

/**
 * TikTok's login page often overlays a "Get the full app experience" sheet.
 * The app is intentionally not installed, so dismiss the sheet for the user.
 */
fun dismissTikTokAppPrompt(webView: WebView) {
    webView.evaluateJavascript(
        """
        (function() {
          if (window.__nsDismissTikTokPrompt) return;
          window.__nsDismissTikTokPrompt = true;
          var labels = ['not now', 'ahora no', 'maybe later', 'más tarde', 'mas tarde'];
          var tries = 0;
          var timer = setInterval(function() {
            tries++;
            var nodes = document.querySelectorAll('button, [role="button"], a, div, span');
            for (var i = 0; i < nodes.length; i++) {
              var el = nodes[i];
              var text = (el.innerText || '').trim().toLowerCase();
              if (text && text.length < 30 && labels.indexOf(text) >= 0) {
                try { el.click(); } catch (e) {}
                clearInterval(timer);
                return;
              }
            }
            if (tries > 24) clearInterval(timer);
          }, 500);
        })();
        """.trimIndent(),
        null,
    )
}

fun fillCredentials(webView: WebView, credentials: SavedCredentials, onResult: (Boolean) -> Unit) {
    val user = JSONObject.quote(credentials.username)
    val pass = JSONObject.quote(credentials.password)
    val script = """
        (function() {
          try {
            const user = $user;
            const pass = $pass;
            const visible = (el) => !!el && (el.offsetWidth > 0 || el.offsetHeight > 0);
            const setValue = (el, value) => {
              if (!el) return false;
              const proto = el.tagName === 'TEXTAREA' ? HTMLTextAreaElement.prototype : HTMLInputElement.prototype;
              const setter = Object.getOwnPropertyDescriptor(proto, 'value')?.set;
              if (setter) setter.call(el, value); else el.value = value;
              el.dispatchEvent(new Event('input', { bubbles: true }));
              el.dispatchEvent(new Event('change', { bubbles: true }));
              return true;
            };
            const find = (selectors) => selectors
              .map((s) => Array.from(document.querySelectorAll(s)).find(visible))
              .find(Boolean);
            let filled = false;
            if (user) {
              const userEl = find([
                'input[type="email"]', 'input[name="email"]', 'input[name="username"]',
                'input[name="user"]', 'input[autocomplete="username"]',
                'input[type="text"]'
              ]);
              if (userEl) filled = setValue(userEl, user) || filled;
            }
            if (pass) {
              const passEl = find([
                'input[type="password"]', 'input[name="password"]',
                'input[name="pass"]', 'input[autocomplete="current-password"]'
              ]);
              if (passEl) filled = setValue(passEl, pass) || filled;
            }
            return filled;
          } catch (e) { return false; }
        })();
    """.trimIndent()
    webView.evaluateJavascript(script) { result ->
        onResult(result?.contains("true") == true)
    }
}

fun injectCleanView(webView: WebView) {
    webView.evaluateJavascript(CLEAN_VIEW_JS, null)
}

/**
 * Hides the embed chrome (profile header, caption, comments, action bar) and
 * turns the largest video/image into a fixed, full-viewport player. The page
 * keeps its own player controls, so play/pause still work.
 */
fun injectFullscreenMedia(webView: WebView, fillScreen: Boolean = false) {
    webView.evaluateJavascript(
        "window.__nsFillScreen=$fillScreen;\n$FULLSCREEN_MEDIA_JS",
        null,
    )
}

fun setFullscreenMediaFit(webView: WebView, fillScreen: Boolean) {
    webView.evaluateJavascript(
        """
        (function() {
          window.__nsFillScreen = $fillScreen;
          var video = document.querySelector('video');
          if (video) {
            try {
              video.style.setProperty(
                'object-fit',
                $fillScreen ? 'cover' : 'contain',
                'important'
              );
              var promise = video.play();
              if (promise && promise.catch) promise.catch(function() {});
            } catch (e) {}
          }
        })();
        """.trimIndent(),
        null,
    )
}

/**
 * Adds a small full-screen button on every video in the timed browser. The
 * button asks the page video to enter fullscreen; WebChromeClient's custom-view
 * callback then hosts it in a full-screen dialog.
 */
fun injectVideoFullscreenButtons(webView: WebView) {
    webView.evaluateJavascript(VIDEO_FULLSCREEN_BUTTONS_JS, null)
}

/**
 * Returns true when the full-screen page has a playing video or a visible image.
 * A page with only a stalled first frame, a video error, or a black carousel
 * returns false so the caller can fall back to the timed browser.
 */
fun probeFullscreenMedia(webView: WebView, onResult: (Boolean) -> Unit) {
    webView.evaluateJavascript(MEDIA_PROBE_JS) { result ->
        onResult(result?.contains("1") == true)
    }
}

/**
 * True when the page contains a video (or a play button for a lazy video).
 * Image posts and carousels return false, so the viewer can stay in the
 * scrollable reader instead of the forced full-screen media mode.
 */
fun probePageVideo(webView: WebView, onResult: (Boolean) -> Unit) {
    webView.evaluateJavascript(PAGE_VIDEO_PROBE_JS) { result ->
        onResult(result?.contains("1") == true)
    }
}

data class PageContentInfo(
    val textLength: Int,
    val hasLargeMedia: Boolean,
    val hasVideo: Boolean,
    val hasMain: Boolean,
    val hasPrimaryColumn: Boolean,
) {
    /**
     * A login wall or an empty shell usually has almost no text and no
     * large media. A real post has a caption, an image or a video.
     */
    fun hasContent(): Boolean = textLength >= 200 || hasLargeMedia || hasVideo
}

fun probePageContent(webView: WebView, onResult: (PageContentInfo) -> Unit) {
    webView.evaluateJavascript(PAGE_CONTENT_PROBE_JS) { result ->
        val parts = result?.trim('"')?.split('|').orEmpty()
        if (parts.size < 5) {
            onResult(PageContentInfo(0, false, false, false, false))
            return@evaluateJavascript
        }
        onResult(
            PageContentInfo(
                textLength = parts[0].toIntOrNull() ?: 0,
                hasLargeMedia = parts[1] == "1",
                hasVideo = parts[2] == "1",
                hasMain = parts[3] == "1",
                hasPrimaryColumn = parts[4] == "1",
            )
        )
    }
}

/** Removes the forced full-screen media styles, restoring the scrollable page. */
fun exitFullscreenMedia(webView: WebView) {
    webView.evaluateJavascript(EXIT_FULLSCREEN_MEDIA_JS, null)
}

private const val TRACKING_JS = """
(function() {
  if (window.__noScrollerTracking) return;
  window.__noScrollerTracking = true;
  var last = 0;
  function ping(kind) {
    var now = Date.now();
    if (now - last < 450) return;
    last = now;
    try { if (window.NoScroller) window.NoScroller.activity(String(kind)); } catch (e) {}
  }
  ['scroll','touchstart','touchend','click','keydown','wheel'].forEach(function(ev) {
    document.addEventListener(ev, function() { ping(ev); }, { passive: true, capture: true });
  });
  document.addEventListener('play', function() { ping('play'); }, true);
  document.addEventListener('playing', function() { ping('playing'); }, true);
  setInterval(function() {
    var videos = document.querySelectorAll('video');
    for (var i = 0; i < videos.length; i++) {
      if (!videos[i].paused && !videos[i].ended) { ping('video'); break; }
    }
  }, 1500);
})();
"""

private const val CLEAN_VIEW_JS = """
(function() {
  try {
    if (!document.getElementById('ns-clean-style')) {
      var style = document.createElement('style');
      style.id = 'ns-clean-style';
      style.textContent = `
      html, body {
        overflow-y: auto !important;
        overscroll-behavior: none !important;
        -webkit-overflow-scrolling: touch;
      }
      header, nav, footer, [role="banner"], [role="navigation"], [role="contentinfo"],
      [data-testid="BottomBar"], [data-testid="sidebarColumn"], [data-testid="TopBar"],
      [data-testid="mobile-topbar"], [data-testid="mobile-bottom-nav"],
      [class*="tiktok-embed-footer"], [class*="DivFooterContainer"],
      [class*="DivBrowserModeContainer"], [id*="onetrust"], [class*="cookie-banner"],
      [class*="CookieBanner"], [class*="app-banner"], [class*="AppBanner"],
      [class*="smart-banner"], [class*="SmartBanner"], [class*="OpenInApp"],
      [class*="open-in-app"], [class*="BottomBanner"], [class*="bottom-banner"] {
        display: none !important;
      }
      video, img { max-width: 100vw !important; }
      video { max-height: 100vh !important; }
    `;
      document.head.appendChild(style);
    }

    document.querySelectorAll('a[target="_blank"]').forEach(function(a) {
      a.target = '_self';
    });
    if (!window.__nsCleanClick) {
      window.__nsCleanClick = true;
      document.addEventListener('click', function(e) {
        var a = e.target && e.target.closest ? e.target.closest('a') : null;
        if (a && a.target === '_blank') { e.preventDefault(); a.target = '_self'; }
      }, true);
    }

    // Instagram's mobile web shell keeps a fixed bottom tab bar with links
    // to the feed, Reels and Explore. Hide that container so the single-post
    // reader does not look like the app's feed.
    function hideBottomNav() {
      try {
        var reels = document.querySelector('a[href*="/reels/"]');
        var explore = document.querySelector('a[href*="/explore/"]');
        if (!reels || !explore) return;
        var el = reels;
        while (el && el !== document.body) {
          var rect = el.getBoundingClientRect();
          var position = getComputedStyle(el).position;
          if (position === 'fixed' && rect.height > 20 &&
              rect.bottom >= innerHeight - 20) {
            el.style.setProperty('display', 'none', 'important');
            return;
          }
          el = el.parentElement;
        }
      } catch (e) {}
    }
    hideBottomNav();
    if (!window.__nsCleanNavTimer) {
      window.__nsCleanNavTimer = true;
      setInterval(hideBottomNav, 1500);
    }

    function playFirstVideo() {
      var video = document.querySelector('video');
      if (!video) return;
      try { video.muted = false; } catch (e) {}
      var promise = video.play();
      if (promise && promise.catch) promise.catch(function() {});
    }
    setTimeout(playFirstVideo, 700);
    setTimeout(playFirstVideo, 1800);
  } catch (e) {}
})();
"""

private const val FULLSCREEN_MEDIA_JS = """(function() {
  try {
    if (!document.getElementById('ns-fullscreen-style')) {
      var style = document.createElement('style');
      style.id = 'ns-fullscreen-style';
      style.textContent = `
        html, body {
          background: #000 !important;
          margin: 0 !important;
          padding: 0 !important;
          overflow: hidden !important;
          overscroll-behavior: none !important;
        }
        body * { visibility: hidden !important; }
        video, img.ns-fullscreen-media {
          visibility: visible !important;
          position: fixed !important;
          top: 0 !important;
          left: 0 !important;
          width: 100vw !important;
          height: 100vh !important;
          max-width: none !important;
          max-height: none !important;
          object-fit: contain !important;
          background: #000 !important;
          z-index: 2147483647 !important;
        }
        [aria-label="Play video"], [aria-label="Play"] {
          visibility: visible !important;
          position: fixed !important;
          top: 50% !important;
          left: 50% !important;
          transform: translate(-50%, -50%) !important;
          width: 64px !important;
          height: 64px !important;
          z-index: 2147483648 !important;
        }
        ::-webkit-scrollbar { display: none !important; }
      `;
      (document.head || document.documentElement).appendChild(style);
    }

    function forcePlay(video) {
      if (!video) return;
      try { video.muted = false; } catch (e) {}
      video.autoplay = true;
      video.setAttribute('playsinline', '');
      video.setAttribute('webkit-playsinline', '');
      var promise = video.play();
      if (promise && promise.catch) promise.catch(function() {});
    }
    function fitVideo(video) {
      if (!video || !video.videoWidth || !video.videoHeight) return;
      try {
        if (typeof window.__nsFillScreen === 'boolean') {
          video.style.setProperty(
            'object-fit',
            window.__nsFillScreen ? 'cover' : 'contain',
            'important'
          );
          return;
        }
        var portrait = video.videoHeight > video.videoWidth;
        video.style.setProperty('object-fit', portrait ? 'cover' : 'contain', 'important');
      } catch (e) {}
    }
    function largestImage() {
      var images = Array.prototype.slice.call(document.images).filter(function(img) {
        return img.naturalWidth >= 200 && img.naturalHeight >= 200;
      });
      if (!images.length) return null;
      images.sort(function(a, b) {
        return (b.naturalWidth * b.naturalHeight) - (a.naturalWidth * a.naturalHeight);
      });
      return images[0];
    }
    function applyMedia() {
      var video = document.querySelector('video');
      if (video) {
        Array.prototype.forEach.call(
          document.querySelectorAll('img.ns-fullscreen-media'),
          function(img) { img.classList.remove('ns-fullscreen-media'); }
        );
        Array.prototype.forEach.call(
          document.querySelectorAll('[aria-label="Play video"], [aria-label="Play"]'),
          function(button) {
            try { button.style.setProperty('visibility', 'hidden', 'important'); } catch (e) {}
          }
        );
        video.controls = true;
        video.style.visibility = 'visible';
        fitVideo(video);
        if (!video.paused && video.currentTime > 0.2) {
          video.dataset.nsStarted = '1';
        }
        video.addEventListener('playing', function() {
          video.dataset.nsStarted = '1';
        }, { once: true });
        if (video.dataset.nsFullscreenPlayed !== '1') {
          video.dataset.nsFullscreenPlayed = '1';
          forcePlay(video);
          video.addEventListener('loadedmetadata', function() { fitVideo(video); forcePlay(video); }, { once: true });
          video.addEventListener('loadeddata', function() { fitVideo(video); forcePlay(video); }, { once: true });
          video.addEventListener('canplay', function() { fitVideo(video); forcePlay(video); }, { once: true });
          var playTries = 0;
          var playTimer = setInterval(function() {
            fitVideo(video);
            if (!video.paused || playTries++ > 10) {
              clearInterval(playTimer);
            } else {
              forcePlay(video);
            }
          }, 1000);
        }
        return true;
      }

      var image = largestImage();
      if (image) image.classList.add('ns-fullscreen-media');

      var playButton = document.querySelector('[aria-label="Play video"], [aria-label="Play"]');
      if (playButton) {
        if (window.__nsPlayClicked !== '1') {
          window.__nsPlayClicked = '1';
          try { playButton.click(); } catch (e) {}
        }
        return false;
      }
      return image != null;
    }

    if (!applyMedia()) {
      var tries = 0;
      var timer = setInterval(function() {
        tries++;
        if (applyMedia() || tries > 24) clearInterval(timer);
      }, 500);
    }
  } catch (e) {}
})();
"""

private const val VIDEO_FULLSCREEN_BUTTONS_JS = """
(function() {
  if (window.__nsVideoFullscreenButtons) return;
  window.__nsVideoFullscreenButtons = true;

  var buttons = new Map();

  function enterFullscreen(video) {
    try {
      if (video.webkitEnterFullscreen) {
        video.webkitEnterFullscreen();
        return;
      }
      if (video.requestFullscreen) {
        video.requestFullscreen();
        return;
      }
      if (video.webkitRequestFullscreen) {
        video.webkitRequestFullscreen();
      }
    } catch (e) {}
  }

  function cleanup() {
    // Feeds replace video nodes as they are recycled. Remove buttons whose
    // video is no longer in the document, otherwise they stay fixed on the
    // screen and pile up at the top.
    buttons.forEach(function(button, video) {
      if (!video || !video.isConnected || !document.documentElement.contains(video)) {
        button.remove();
        buttons.delete(video);
      }
    });
  }

  function placeAll() {
    cleanup();
    document.querySelectorAll('video').forEach(function(video) {
      var button = buttons.get(video);
      if (!button) return;
      var rect = video.getBoundingClientRect();
      var visibleTop = Math.max(0, rect.top);
      var visibleBottom = Math.min(window.innerHeight, rect.bottom);
      var visibleHeight = visibleBottom - visibleTop;
      var horizontallyVisible = rect.right > 60 && rect.left < window.innerWidth - 60;
      // Only show the button while the top of the video is on screen. Once
      // the post scrolls up, the button goes with it instead of sticking to
      // the status bar.
      var topVisible = rect.top >= 0 && rect.top <= window.innerHeight - 60;
      if (rect.width < 80 || visibleHeight < 80 ||
          !horizontallyVisible || !topVisible) {
        button.style.display = 'none';
        return;
      }
      button.style.display = 'flex';
      button.style.left = Math.max(8, rect.left + rect.width - 46) + 'px';
      button.style.top = (rect.top + 8) + 'px';
    });
  }

  function add(video) {
    if (!video || buttons.has(video)) return;
    var button = document.createElement('button');
    button.type = 'button';
    button.setAttribute('aria-label', 'Full screen');
    button.textContent = '⛶';
    button.style.cssText =
      'position:fixed;z-index:2147483647;width:36px;height:36px;padding:0;' +
      'border:1px solid rgba(255,255,255,.55);border-radius:50%;' +
      'background:rgba(0,0,0,.55);color:#fff;font-size:20px;line-height:1;' +
      'display:flex;align-items:center;justify-content:center;cursor:pointer;';
    button.addEventListener('click', function(event) {
      event.preventDefault();
      event.stopPropagation();
      enterFullscreen(video);
    }, true);
    document.body.appendChild(button);
    buttons.set(video, button);
    placeAll();
  }

  function scan() {
    cleanup();
    document.querySelectorAll('video').forEach(add);
  }

  scan();
  new MutationObserver(scan).observe(document.documentElement, {
    childList: true,
    subtree: true
  });
  window.addEventListener('scroll', placeAll, { passive: true });
  window.addEventListener('resize', placeAll);
  setInterval(placeAll, 900);
})();
"""

private const val PAGE_VIDEO_PROBE_JS = """
(function() {
  try {
    if (document.querySelector('video')) return '1';
    if (document.querySelector('[aria-label="Play video"], [aria-label="Play"]')) return '1';
    return '0';
  } catch (e) {
    return '0';
  }
})();
"""

private const val PAGE_CONTENT_PROBE_JS = """
(function() {
  try {
    var text = (document.body && document.body.innerText || '').trim();
    var largeMedia = false;
    var media = document.querySelectorAll('img, video');
    for (var i = 0; i < media.length; i++) {
      var rect = media[i].getBoundingClientRect();
      if (rect.width > 150 && rect.height > 150) {
        largeMedia = true;
        break;
      }
    }
    var hasVideo = false;
    var videos = document.querySelectorAll('video');
    for (var j = 0; j < videos.length; j++) {
      var videoRect = videos[j].getBoundingClientRect();
      if (videoRect.width > 100 && videoRect.height > 100) {
        hasVideo = true;
        break;
      }
    }
    if (!hasVideo) {
      var play = document.querySelector('[aria-label="Play video"], [aria-label="Play"]');
      if (play) {
        var playRect = play.getBoundingClientRect();
        hasVideo = playRect.width > 0 && playRect.height > 0;
      }
    }
    var hasMain = !!document.querySelector('main, [role="main"]');
    var hasPrimary = !!document.querySelector('[data-testid="primaryColumn"]');
    return [
      text.length,
      largeMedia ? 1 : 0,
      hasVideo ? 1 : 0,
      hasMain ? 1 : 0,
      hasPrimary ? 1 : 0
    ].join('|');
  } catch (e) {
    return '0|0|0|0|0';
  }
})();
"""

private const val EXIT_FULLSCREEN_MEDIA_JS = """
(function() {
  try {
    var style = document.getElementById('ns-fullscreen-style');
    if (style) style.remove();
    Array.prototype.forEach.call(
      document.querySelectorAll('img.ns-fullscreen-media'),
      function(img) {
        img.classList.remove('ns-fullscreen-media');
        img.style.removeProperty('visibility');
      }
    );
    Array.prototype.forEach.call(document.querySelectorAll('video'), function(video) {
      ['visibility', 'position', 'top', 'left', 'width', 'height',
       'max-width', 'max-height', 'object-fit', 'background', 'z-index'
      ].forEach(function(prop) { video.style.removeProperty(prop); });
    });
    Array.prototype.forEach.call(
      document.querySelectorAll('[aria-label="Play video"], [aria-label="Play"]'),
      function(button) { button.style.removeProperty('visibility'); }
    );
  } catch (e) {}
})();
"""

private const val MEDIA_PROBE_JS = """
(function() {
  try {
    var video = document.querySelector('video');
    if (video) {
      var playing = !video.paused && (
        video.currentTime > 0.2 ||
        video.readyState >= 3 ||
        video.dataset.nsStarted === '1'
      );
      return (playing && !video.error) ? '1' : '0';
    }
    var fullscreenImage = document.querySelector('img.ns-fullscreen-media');
    if (fullscreenImage) {
      var rect = fullscreenImage.getBoundingClientRect();
      if (rect.width > 20 && rect.height > 20 && fullscreenImage.naturalWidth > 0) {
        return '1';
      }
    }
    return '0';
  } catch (e) {
    return '0';
  }
})();
"""
