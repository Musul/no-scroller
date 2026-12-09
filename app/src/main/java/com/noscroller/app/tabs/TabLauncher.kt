package com.noscroller.app.tabs

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.SystemClock
import androidx.browser.customtabs.CustomTabsClient
import androidx.browser.customtabs.CustomTabsIntent
import com.noscroller.app.MainActivity
import com.noscroller.app.R
import com.noscroller.app.data.SocialNetwork

/**
 * Opens a link in a Chrome Custom Tab.
 *
 * This is the only way No-Scroller shows anything that needs a login: the
 * session belongs to the user's own browser, so the app never sees a cookie, a
 * password or a token. The price is that the app cannot block the feed inside
 * the tab, so the daily budget is enforced by counting the time and refusing to
 * open anything else once it is spent.
 */
object TabLauncher {

    /** Returns false when no browser on the device can take the link. */
    fun open(
        context: Context,
        url: String,
        network: SocialNetwork,
        usedMillis: Long,
        budgetMillis: Long,
        hardLimits: Boolean,
        notifications: Boolean,
        overlay: Boolean,
    ): Boolean {
        // No-Scroller is the default handler for these domains, so an implicit
        // ACTION_VIEW would resolve straight back into this app and loop. The
        // tab has to be aimed at a real browser package.
        val browser = browserPackage(context) ?: return false

        val startElapsed = SystemClock.elapsedRealtime()
        val backIntent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val backPending = PendingIntent.getActivity(
            context,
            1,
            backIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val customTabs = CustomTabsIntent.Builder()
            .setShowTitle(true)
            .setShareState(CustomTabsIntent.SHARE_STATE_OFF)
            .setBookmarksButtonEnabled(false)
            .setDownloadButtonEnabled(false)
            .addMenuItem(context.getString(R.string.tab_menu_back), backPending)
            .build()
        customTabs.intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        customTabs.intent.setPackage(browser)

        TabSession.start(
            context = context,
            network = network,
            startElapsed = startElapsed,
            usedAtStartMillis = usedMillis,
            budgetMillis = budgetMillis,
            hardLimits = hardLimits,
            notifications = notifications,
            overlay = overlay,
        )

        val launched = runCatching {
            customTabs.launchUrl(context, Uri.parse(url))
        }.isSuccess
        if (launched) return true

        TabSession.end(context)
        val fallback = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .setPackage(browser)
        return runCatching { context.startActivity(fallback) }.isSuccess
    }

    /**
     * A browser that supports Custom Tabs, never No-Scroller itself.
     * `CustomTabsClient` is asked first because it returns the browser the
     * system would use for a Custom Tab.
     */
    private fun browserPackage(context: Context): String? {
        val self = context.packageName
        val customTabsProvider = runCatching {
            CustomTabsClient.getPackageName(context, null)
        }.getOrNull()
        if (!customTabsProvider.isNullOrBlank() && customTabsProvider != self) {
            return customTabsProvider
        }
        val browsers = runCatching {
            context.packageManager.queryIntentActivities(
                Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")),
                PackageManager.MATCH_DEFAULT_ONLY,
            ).map { it.activityInfo.packageName }
        }.getOrNull().orEmpty()
        return browsers.distinct().firstOrNull { it != self }
    }
}
