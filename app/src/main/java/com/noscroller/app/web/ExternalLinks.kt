package com.noscroller.app.web

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.WebView
import android.widget.Toast
import com.noscroller.app.R

/**
 * Sends links that are meant to open another app (WhatsApp, Telegram, mail,
 * phone, store links, `intent://` URIs, ...) to the system instead of letting
 * the WebView show a download page or swallow the navigation.
 *
 * Returns true when the WebView must not load the URL.
 */
object ExternalLinks {
    fun handle(context: Context, webView: WebView, uri: Uri, hasGesture: Boolean): Boolean {
        val scheme = uri.scheme?.lowercase().orEmpty()
        if (scheme == "about") return false
        if (scheme == "javascript" || scheme == "data" || scheme == "blob" ||
            scheme == "file" || scheme == "content"
        ) {
            return true
        }
        if (scheme == "http" || scheme == "https") {
            val appUri = appUriForWebLink(uri) ?: return false
            val intent = Intent(Intent.ACTION_VIEW, appUri)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return launch(context, intent)
        }
        if (scheme == "intent") {
            return handleIntentUri(context, webView, uri, hasGesture)
        }

        val intent = Intent(Intent.ACTION_VIEW, uri)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (launch(context, intent)) return true
        if (hasGesture) {
            Toast.makeText(context, R.string.no_app_for_link, Toast.LENGTH_SHORT).show()
        }
        return true
    }

    private fun handleIntentUri(
        context: Context,
        webView: WebView,
        uri: Uri,
        hasGesture: Boolean,
    ): Boolean {
        val intent = runCatching {
            Intent.parseUri(uri.toString(), Intent.URI_INTENT_SCHEME)
        }.getOrNull()
        if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (launch(context, intent)) return true
            val fallback = intent.getStringExtra("browser_fallback_url")
            if (!fallback.isNullOrBlank()) {
                webView.loadUrl(fallback)
                return true
            }
        }
        if (hasGesture) {
            Toast.makeText(context, R.string.no_app_for_link, Toast.LENGTH_SHORT).show()
        }
        return true
    }

    /**
     * Web links whose only job is to hand off to an installed app. If the app
     * is missing, the caller lets the normal web page load.
     */
    private fun appUriForWebLink(uri: Uri): Uri? {
        val host = uri.host?.lowercase().orEmpty()
        val path = uri.path.orEmpty()

        return when {
            host == "wa.me" || host == "www.wa.me" -> {
                val phone = path.trim('/').substringBefore('/')
                when {
                    phone.isNotEmpty() && phone.all(Char::isDigit) ->
                        whatsappUri(phone, uri.getQueryParameter("text"))
                    phone.isEmpty() && !uri.getQueryParameter("text").isNullOrBlank() ->
                        whatsappUri(null, uri.getQueryParameter("text"))
                    else -> null
                }
            }
            (host == "api.whatsapp.com" || host == "web.whatsapp.com") &&
                path.startsWith("/send") -> {
                val phone = uri.getQueryParameter("phone")
                if (phone.isNullOrBlank() && uri.getQueryParameter("text").isNullOrBlank()) {
                    null
                } else {
                    whatsappUri(phone, uri.getQueryParameter("text"))
                }
            }
            host == "chat.whatsapp.com" && path.trim('/').isNotEmpty() ->
                Uri.parse("whatsapp://chat").buildUpon()
                    .appendQueryParameter("code", path.trim('/'))
                    .build()
            host == "t.me" || host == "www.t.me" || host == "telegram.me" ||
                host == "www.telegram.me" -> telegramUri(path)
            else -> null
        }
    }

    private fun whatsappUri(phone: String?, text: String?): Uri {
        val builder = Uri.parse("whatsapp://send").buildUpon()
        if (!phone.isNullOrBlank()) {
            val digits = phone.filter { it.isDigit() || it == '+' }
            if (digits.isNotEmpty()) builder.appendQueryParameter("phone", digits)
        }
        if (!text.isNullOrBlank()) builder.appendQueryParameter("text", text)
        return builder.build()
    }

    private fun telegramUri(path: String): Uri? {
        val clean = path.trim('/')
        if (clean.isEmpty()) return null
        val first = clean.substringBefore('/')
        val rest = clean.substringAfter('/', "")
        return when {
            first.startsWith("+") && first.length > 1 ->
                Uri.parse("tg://join").buildUpon()
                    .appendQueryParameter("invite", first.drop(1))
                    .build()
            clean.startsWith("joinchat/") && clean.length > "joinchat/".length ->
                Uri.parse("tg://join").buildUpon()
                    .appendQueryParameter("invite", clean.substringAfter("joinchat/"))
                    .build()
            first.matches(USERNAME) -> Uri.parse("tg://resolve").buildUpon()
                .appendQueryParameter("domain", first)
                .apply {
                    if (rest.isNotEmpty() && rest.all(Char::isDigit)) {
                        appendQueryParameter("post", rest)
                    }
                }
                .build()
            else -> null
        }
    }

    private fun launch(context: Context, intent: Intent): Boolean {
        return try {
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    private val USERNAME = Regex("[A-Za-z0-9_]{4,}")
}
