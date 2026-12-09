package com.noscroller.app.data

import kotlinx.serialization.Serializable
import java.util.UUID

/**
 * A social network No-Scroller knows about.
 *
 * No-Scroller never authenticates against any of them: there is no login URL,
 * no session cookie and no credential storage anywhere in the app. Everything
 * the app shows comes from public pages and public embed endpoints.
 */
@Serializable
enum class SocialNetwork(
    val key: String,
    val homeUrl: String,
    val hosts: List<String>,
) {
    FACEBOOK(
        key = "facebook",
        homeUrl = "https://m.facebook.com/",
        hosts = listOf("facebook.com", "fb.watch", "fb.me"),
    ),
    INSTAGRAM(
        key = "instagram",
        homeUrl = "https://www.instagram.com/",
        hosts = listOf("instagram.com", "ig.me"),
    ),
    TIKTOK(
        key = "tiktok",
        homeUrl = "https://www.tiktok.com/",
        hosts = listOf("tiktok.com"),
    ),
    X(
        key = "x",
        homeUrl = "https://x.com/home",
        hosts = listOf("x.com", "twitter.com", "t.co"),
    );

    companion object {
        fun fromKey(key: String?): SocialNetwork? = entries.firstOrNull { it.key == key }
    }
}

@Serializable
data class SavedLink(
    val id: String = UUID.randomUUID().toString(),
    val url: String,
    val network: SocialNetwork? = null,
    val title: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val source: String = "received",
)

@Serializable
data class AppSettings(
    val language: String = "system",
    val themeMode: String = "amoled",
    val limits: Map<String, Int> = defaultLimits(),
    val hardLimits: Boolean = true,
    val publicResolvers: Boolean = true,
    val pinSalt: String? = null,
    val pinHash: String? = null,
    val appLock: Boolean = false,
    val onboardingDismissed: Boolean = false,
    val autoUpdate: Boolean = true,
    /** Show a notification with the remaining time while a browser tab is open. */
    val notificationsEnabled: Boolean = true,
    /** Cover the open browser tab with a blocking overlay when the budget runs out. */
    val blockOverlayEnabled: Boolean = false,
    /** Bumped by the one-time cleanup that removes sessions from older builds. */
    val migrationVersion: Int = 0,
) {
    fun limitFor(network: SocialNetwork): Int = (limits[network.key] ?: 20).coerceIn(1, 240)

    fun hasPin(): Boolean = !pinSalt.isNullOrBlank() && !pinHash.isNullOrBlank()

    companion object {
        fun defaultLimits(): Map<String, Int> = SocialNetwork.entries.associate { it.key to 20 }
    }
}

@Serializable
data class UsageState(
    val date: String = "",
    val used: Map<String, Long> = emptyMap(),
) {
    fun usedMillis(network: SocialNetwork): Long = used[network.key] ?: 0L
}
