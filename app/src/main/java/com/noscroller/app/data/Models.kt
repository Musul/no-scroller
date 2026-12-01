package com.noscroller.app.data

import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
enum class SocialNetwork(
    val key: String,
    val homeUrl: String,
    val loginUrl: String,
    val cookieUrl: String,
    val hosts: List<String>,
    val authCookies: List<String>,
) {
    FACEBOOK(
        key = "facebook",
        homeUrl = "https://m.facebook.com/",
        loginUrl = "https://m.facebook.com/login.php",
        cookieUrl = "https://www.facebook.com",
        hosts = listOf("facebook.com", "fb.watch", "fb.me"),
        authCookies = listOf("c_user", "xs"),
    ),
    INSTAGRAM(
        key = "instagram",
        homeUrl = "https://www.instagram.com/",
        loginUrl = "https://www.instagram.com/accounts/login/",
        cookieUrl = "https://www.instagram.com",
        hosts = listOf("instagram.com", "ig.me"),
        authCookies = listOf("sessionid", "ds_user_id"),
    ),
    TIKTOK(
        key = "tiktok",
        homeUrl = "https://www.tiktok.com/",
        loginUrl = "https://www.tiktok.com/login",
        cookieUrl = "https://www.tiktok.com",
        hosts = listOf("tiktok.com"),
        authCookies = listOf("sessionid", "sid_tt", "sid_guard"),
    ),
    X(
        key = "x",
        homeUrl = "https://x.com/home",
        loginUrl = "https://x.com/i/flow/login",
        cookieUrl = "https://x.com",
        hosts = listOf("x.com", "twitter.com", "t.co"),
        authCookies = listOf("auth_token", "ct0"),
    );

    companion object {
        fun fromKey(key: String?): SocialNetwork? = entries.firstOrNull { it.key == key }
    }
}

@Serializable
data class Account(
    val id: String = UUID.randomUUID().toString(),
    val network: SocialNetwork,
    val label: String,
    val loggedIn: Boolean = false,
    val isDefault: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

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
    val idleSeconds: Int = 10,
    val publicResolvers: Boolean = true,
    val pinSalt: String? = null,
    val pinHash: String? = null,
    val appLock: Boolean = false,
    val onboardingDismissed: Boolean = false,
    val autoUpdate: Boolean = true,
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

@Serializable
data class SavedCredentials(
    val username: String = "",
    val password: String = "",
)

data class AccountWithUsage(
    val account: Account,
    val usedMillis: Long,
    val limitMillis: Long,
) {
    val remainingMillis: Long get() = (limitMillis - usedMillis).coerceAtLeast(0L)
}
