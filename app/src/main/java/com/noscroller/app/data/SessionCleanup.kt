package com.noscroller.app.data

import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebStorage
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewFeature
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * One-time cleanup of everything older builds stored about accounts.
 *
 * Builds up to 1.6.1 kept a login inside the app: a session per account in a
 * WebView profile, a copy of those cookies in SharedPreferences, and an
 * encrypted credential vault. Installing the new version over the old one would
 * keep all of that alive, so the first launch wipes it.
 */
object SessionCleanup {
    const val TARGET_VERSION = 1

    private const val CREDENTIALS_PREFS = "noscroller_credentials"
    private const val COOKIE_SNAPSHOT_PREFS = "noscroller_cookies"

    suspend fun run(context: Context, repository: AppRepository) {
        withContext(Dispatchers.Main.immediate) {
            // Per-account WebView profiles: cookies plus web storage.
            if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
                runCatching {
                    val store = ProfileStore.getInstance()
                    store.getAllProfileNames().forEach { name ->
                        runCatching { store.deleteProfile(name) }
                    }
                }
            }
            // The default WebView jar, where anonymous browsing happens now.
            runCatching {
                val manager = CookieManager.getInstance()
                manager.removeAllCookies(null)
                manager.flush()
            }
            runCatching { WebStorage.getInstance().deleteAllData() }
        }

        runCatching { context.deleteSharedPreferences(CREDENTIALS_PREFS) }
        runCatching { context.deleteSharedPreferences(COOKIE_SNAPSHOT_PREFS) }
        runCatching { repository.clearLegacyAccounts() }
    }
}
