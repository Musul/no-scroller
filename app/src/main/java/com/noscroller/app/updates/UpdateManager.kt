package com.noscroller.app.updates

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.noscroller.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

data class UpdateInfo(
    val version: String,
    val tag: String,
    val notes: String?,
    val apkUrl: String?,
    val releaseUrl: String?,
    val sizeBytes: Long,
    val sha256: String?,
)

sealed interface UpdateCheckResult {
    data class Available(val info: UpdateInfo) : UpdateCheckResult
    data object UpToDate : UpdateCheckResult
    data class Failed(val releaseUrl: String? = null) : UpdateCheckResult
}

enum class InstallResult {
    STARTED,
    PERMISSION_REQUIRED,
    NO_INSTALLER,
}

/**
 * Reads the latest GitHub Release for the project, downloads its APK and
 * hands it to the Android package installer. Android never allows a normal
 * sideloaded app to install silently, so the final confirmation is the system
 * dialog. Everything else (check, download, launch) is automatic.
 */
class UpdateManager(private val context: Context) {
    enum class Validation {
        OK,
        SIGNATURE,
        INVALID,
        OLDER,
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .callTimeout(180, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    suspend fun check(): UpdateCheckResult = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(API_URL)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "No-Scroller/${BuildConfig.VERSION_NAME}")
            .build()
        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext UpdateCheckResult.Failed()
                }
                val body = response.body?.string().orEmpty()
                val json = runCatching { JSONObject(body) }.getOrNull()
                    ?: return@withContext UpdateCheckResult.Failed()
                if (json.optBoolean("draft") || json.optBoolean("prerelease")) {
                    return@withContext UpdateCheckResult.UpToDate
                }
                val releaseUrl = json.optString("html_url")
                    .takeIf { it.startsWith("http") }
                val tag = json.optString("tag_name").ifBlank { json.optString("name") }
                if (tag.isBlank()) return@withContext UpdateCheckResult.Failed(releaseUrl)
                if (!isNewer(tag, BuildConfig.VERSION_NAME)) {
                    return@withContext UpdateCheckResult.UpToDate
                }
                val asset = latestApkAsset(json)
                    ?: return@withContext UpdateCheckResult.Failed(releaseUrl)
                val downloadUrl = asset.optString("browser_download_url")
                    .takeIf { it.startsWith("http") }
                    ?: return@withContext UpdateCheckResult.Failed(releaseUrl)
                val digest = asset.optString("digest")
                    .removePrefix("sha256:")
                    .takeIf { it.isNotBlank() }
                UpdateCheckResult.Available(
                    UpdateInfo(
                        version = tag.trim().removePrefix("v").removePrefix("V"),
                        tag = tag,
                        notes = json.optString("body").takeIf { it.isNotBlank() },
                        apkUrl = downloadUrl,
                        releaseUrl = releaseUrl,
                        sizeBytes = asset.optLong("size", 0L),
                        sha256 = digest,
                    )
                )
            }
        } catch (_: Exception) {
            UpdateCheckResult.Failed()
        }
    }

    suspend fun download(
        info: UpdateInfo,
        onProgress: (Int) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        val apkUrl = info.apkUrl ?: error("No APK URL")
        val dir = File(context.filesDir, "updates").apply { mkdirs() }
        val safeVersion = info.version
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .ifBlank { "latest" }
        val target = File(dir, "NoScroller-$safeVersion.apk")
        val temp = File(dir, "$safeVersion.apk.part")
        dir.listFiles()
            ?.filter { it.name.endsWith(".apk") && it.name != target.name }
            ?.forEach { it.delete() }
        if (temp.exists()) temp.delete()

        val request = Request.Builder()
            .url(apkUrl)
            .header("User-Agent", "No-Scroller/${BuildConfig.VERSION_NAME}")
            .header("Accept", "application/vnd.android.package-archive,*/*")
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("Download HTTP ${response.code}")
            val body = response.body ?: error("Empty download")
            val total = body.contentLength()
            var read = 0L
            body.byteStream().use { input ->
                FileOutputStream(temp).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        read += count
                        if (total > 0) {
                            onProgress(((read * 100L) / total).toInt().coerceIn(0, 99))
                        }
                    }
                }
            }
        }

        if (!isZip(temp) || temp.length() < 1_024L) {
            temp.delete()
            error("Not an APK")
        }
        val expected = info.sha256
        if (!expected.isNullOrBlank() && !sha256(temp).equals(expected, ignoreCase = true)) {
            temp.delete()
            error("Checksum mismatch")
        }
        if (target.exists()) target.delete()
        if (!temp.renameTo(target)) {
            temp.copyTo(target, overwrite = true)
            temp.delete()
        }
        onProgress(100)
        target
    }

    suspend fun validate(file: File): Validation = withContext(Dispatchers.IO) {
        if (!isZip(file)) return@withContext Validation.INVALID
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }
        val archive = runCatching {
            context.packageManager.getPackageArchiveInfo(file.absolutePath, flags)
        }.getOrNull() ?: return@withContext Validation.INVALID
        if (archive.packageName != context.packageName) {
            return@withContext Validation.INVALID
        }
        val archiveVersionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            archive.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            archive.versionCode.toLong()
        }
        if (archiveVersionCode <= BuildConfig.VERSION_CODE) {
            return@withContext Validation.OLDER
        }

        val installed = runCatching {
            context.packageManager.getPackageInfo(context.packageName, flags)
        }.getOrNull() ?: return@withContext Validation.OK
        val newSignatures = signaturesOf(archive)
        val oldSignatures = signaturesOf(installed)
        if (newSignatures.isEmpty() || oldSignatures.isEmpty()) {
            return@withContext Validation.OK
        }
        val matches = newSignatures.any { new ->
            oldSignatures.any { old -> new.contentEquals(old) }
        }
        if (matches) Validation.OK else Validation.SIGNATURE
    }

    fun install(file: File): InstallResult {
        if (!file.isFile) return InstallResult.NO_INSTALLER
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            openUnknownSourcesSettings()
            return InstallResult.PERMISSION_REQUIRED
        }
        val uri = runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }.getOrNull() ?: return InstallResult.NO_INSTALLER
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            clipData = ClipData.newRawUri("apk", uri)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return try {
            context.startActivity(intent)
            InstallResult.STARTED
        } catch (_: ActivityNotFoundException) {
            InstallResult.NO_INSTALLER
        } catch (_: SecurityException) {
            openUnknownSourcesSettings()
            InstallResult.PERMISSION_REQUIRED
        }
    }

    fun openReleasePage(url: String): Boolean {
        return runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(url))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            true
        }.getOrDefault(false)
    }

    private fun openUnknownSourcesSettings() {
        val packageUri = Uri.parse("package:${context.packageName}")
        val intents = listOf(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, packageUri),
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri),
        )
        for (intent in intents) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { context.startActivity(intent) }.isSuccess) return
        }
    }

    private fun latestApkAsset(json: JSONObject): JSONObject? {
        val assets = json.optJSONArray("assets") ?: return null
        var fallback: JSONObject? = null
        for (index in 0 until assets.length()) {
            val asset = assets.optJSONObject(index) ?: continue
            val name = asset.optString("name")
            val type = asset.optString("content_type")
            val isApk = name.endsWith(".apk", ignoreCase = true) ||
                type == "application/vnd.android.package-archive"
            if (!isApk || name.contains("debug", ignoreCase = true)) continue
            if (name.contains("noscroller", ignoreCase = true) ||
                name.contains("no-scroller", ignoreCase = true)
            ) {
                return asset
            }
            if (fallback == null) fallback = asset
        }
        return fallback
    }

    @Suppress("DEPRECATION")
    private fun signaturesOf(info: PackageInfo): List<ByteArray> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.apkContentsSigners?.map { it.toByteArray() }.orEmpty()
        } else {
            info.signatures?.map { it.toByteArray() }.orEmpty()
        }
    }

    private fun isZip(file: File): Boolean {
        if (!file.isFile || file.length() < 4) return false
        return runCatching {
            file.inputStream().use { input ->
                val header = ByteArray(4)
                input.read(header) == 4 &&
                    header[0] == 0x50.toByte() &&
                    header[1] == 0x4B.toByte()
            }
        }.getOrDefault(false)
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { byte -> "%02x".format(byte) }
    }

    companion object {
        private const val OWNER = "Musul"
        private const val REPO = "no-scroller"
        private const val API_URL = "https://api.github.com/repos/$OWNER/$REPO/releases/latest"

        /**
         * Numeric dot-version comparison. v1.10.0 is newer than v1.9.9, and
         * "No-Scroller 1.5.0" works as well as "v1.5.0".
         */
        fun isNewer(remote: String, local: String): Boolean {
            val remoteParts = versionParts(remote)
            val localParts = versionParts(local)
            if (remoteParts.isEmpty()) return false
            val size = maxOf(remoteParts.size, localParts.size)
            for (index in 0 until size) {
                val remoteValue = remoteParts.getOrElse(index) { 0 }
                val localValue = localParts.getOrElse(index) { 0 }
                if (remoteValue != localValue) return remoteValue > localValue
            }
            return false
        }

        private fun versionParts(raw: String): List<Int> {
            val match = Regex("""\d+(?:\.\d+)*""").find(raw) ?: return emptyList()
            return match.value.split('.').mapNotNull { it.toIntOrNull() }
        }
    }
}
