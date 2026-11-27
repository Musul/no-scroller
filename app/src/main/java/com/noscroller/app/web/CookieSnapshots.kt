package com.noscroller.app.web

import android.content.Context
import android.webkit.CookieManager
import com.noscroller.app.data.Account
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.coroutines.resume

/**
 * Best-effort session isolation for WebView versions without multi-profile support.
 * Modern WebViews use SessionManager profiles instead, so this path is a fallback.
 */
class CookieSnapshots(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("noscroller_cookies", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    @Serializable
    private data class Snapshot(val cookies: Map<String, String> = emptyMap())

    fun save(account: Account, cookieManager: CookieManager) {
        val urls = urlsFor(account)
        val cookies = urls.mapNotNull { url ->
            runCatching { cookieManager.getCookie(url) }
                .getOrNull()
                ?.takeIf { it.isNotBlank() }
                ?.let { url to it }
        }.toMap()
        prefs.edit().putString(account.id, json.encodeToString(Snapshot(cookies))).apply()
    }

    suspend fun restore(account: Account, cookieManager: CookieManager) {
        withContext(Dispatchers.Main.immediate) {
            withTimeoutOrNull(1_500) {
                suspendCancellableCoroutine<Unit> { continuation ->
                    cookieManager.removeAllCookies { continuation.resume(Unit) }
                }
            }
            val snapshot = prefs.getString(account.id, null)?.let { raw ->
                runCatching { json.decodeFromString<Snapshot>(raw) }.getOrNull()
            }
            snapshot?.cookies?.forEach { (url, cookieString) ->
                cookieString.split(';').forEach { pair ->
                    val trimmed = pair.trim()
                    if (trimmed.isNotEmpty()) {
                        runCatching { cookieManager.setCookie(url, trimmed) }
                    }
                }
            }
            runCatching { cookieManager.flush() }
        }
    }

    fun clear(account: Account) {
        prefs.edit().remove(account.id).apply()
    }

    fun clearAll() {
        prefs.edit().clear().apply()
    }

    private fun urlsFor(account: Account): List<String> {
        val hosts = account.network.hosts
        return buildList {
            add(account.network.cookieUrl)
            hosts.forEach { host ->
                add("https://www.$host")
                add("https://m.$host")
                add("https://$host")
            }
        }.distinct()
    }
}
