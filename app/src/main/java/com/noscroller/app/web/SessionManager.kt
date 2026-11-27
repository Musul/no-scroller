package com.noscroller.app.web

import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebView
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.noscroller.app.data.Account
import com.noscroller.app.data.SocialNetwork
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

object SessionManager {
    fun profilesSupported(): Boolean = runCatching {
        WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)
    }.getOrDefault(false)

    fun profileName(accountId: String): String =
        "ns_" + accountId.replace(Regex("[^A-Za-z0-9]"), "").take(48)

    fun applyProfile(webView: WebView, account: Account?): Boolean {
        if (account == null || !profilesSupported()) return false
        return try {
            WebViewCompat.setProfile(webView, profileName(account.id))
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun cookieManager(account: Account?): CookieManager {
        if (account != null && profilesSupported()) {
            runCatching {
                val profile = ProfileStore.getInstance().getOrCreateProfile(profileName(account.id))
                return profile.cookieManager
            }
        }
        return CookieManager.getInstance()
    }

    suspend fun cookiesFor(account: Account?, url: String): String? = withContext(Dispatchers.Main.immediate) {
        runCatching { cookieManager(account).getCookie(url) }.getOrNull()
    }

    suspend fun hasSession(account: Account): Boolean = withContext(Dispatchers.Main.immediate) {
        val cookies = runCatching {
            cookieManager(account).getCookie(account.network.cookieUrl)
        }.getOrNull() ?: return@withContext false
        account.network.authCookies.any { name ->
            Regex("(^|;\\s*)" + Regex.escape(name) + "=").containsMatchIn(cookies)
        }
    }

    suspend fun snapshotFallback(context: Context, account: Account) {
        if (profilesSupported()) return
        CookieSnapshots(context).save(account, CookieManager.getInstance())
    }

    suspend fun restoreFallback(context: Context, account: Account) {
        if (profilesSupported()) return
        CookieSnapshots(context).restore(account, CookieManager.getInstance())
    }

    suspend fun clearProfile(account: Account) {
        if (!profilesSupported()) return
        withContext(Dispatchers.Main.immediate) {
            runCatching {
                val store = ProfileStore.getInstance()
                val name = profileName(account.id)
                val profile = store.getProfile(name) ?: return@runCatching
                profile.cookieManager.removeAllCookies(null)
                runCatching { profile.webStorage.deleteAllData() }
                delay(80)
                store.deleteProfile(name)
            }
        }
    }

    /**
     * Clears cookies and web storage without deleting the profile. This can be
     * called while the login WebView is still alive, which makes it safe for a
     * "clear session and retry" action.
     */
    suspend fun clearSession(account: Account) = withContext(Dispatchers.Main.immediate) {
        if (profilesSupported()) {
            runCatching {
                val profile = ProfileStore.getInstance()
                    .getOrCreateProfile(profileName(account.id))
                profile.cookieManager.removeAllCookies(null)
                runCatching { profile.webStorage.deleteAllData() }
                delay(80)
                profile.cookieManager.flush()
            }
        } else {
            val manager = CookieManager.getInstance()
            val urls = buildList {
                add(account.network.cookieUrl)
                account.network.hosts.forEach { host ->
                    add("https://$host")
                    add("https://www.$host")
                    add("https://m.$host")
                }
            }.distinct()
            urls.forEach { url ->
                runCatching { manager.getCookie(url) }.getOrNull()
                    ?.split(';')
                    ?.map { it.substringBefore('=').trim() }
                    ?.filter { it.isNotBlank() }
                    ?.forEach { name ->
                        runCatching { manager.setCookie(url, "$name=; Max-Age=0; path=/") }
                    }
            }
            runCatching { manager.flush() }
        }
    }

    suspend fun clearAllProfiles(accounts: List<Account>) {
        accounts.forEach { clearProfile(it) }
        if (!profilesSupported()) {
            withContext(Dispatchers.Main.immediate) {
                CookieManager.getInstance().removeAllCookies(null)
            }
        }
    }

    fun networkFromUrl(url: String): SocialNetwork? {
        val host = runCatching { java.net.URI(url).host?.lowercase() }.getOrNull() ?: return null
        return SocialNetwork.entries.firstOrNull { network ->
            network.hosts.any { h -> host == h || host.endsWith(".$h") }
        }
    }
}
