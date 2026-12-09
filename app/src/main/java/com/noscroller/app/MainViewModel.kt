package com.noscroller.app

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.noscroller.app.data.AppRepository
import com.noscroller.app.data.AppSettings
import com.noscroller.app.data.PinHasher
import com.noscroller.app.data.SavedLink
import com.noscroller.app.data.SessionCleanup
import com.noscroller.app.data.SocialNetwork
import com.noscroller.app.data.UsageState
import com.noscroller.app.links.LinkParser
import com.noscroller.app.links.LinkResolution
import com.noscroller.app.links.LinkResolver
import com.noscroller.app.tabs.TabLauncher
import com.noscroller.app.updates.InstallResult
import com.noscroller.app.updates.UpdateCheckResult
import com.noscroller.app.updates.UpdateInfo
import com.noscroller.app.updates.UpdateManager
import com.noscroller.app.web.defaultUserAgent
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.time.LocalDate

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val info: UpdateInfo) : UpdateState
    data class Downloading(val info: UpdateInfo, val progress: Int) : UpdateState
    data class Ready(val info: UpdateInfo, val file: File) : UpdateState
    data class Failed(
        @StringRes val message: Int,
        val releaseUrl: String? = null,
    ) : UpdateState
}

/**
 * No-Scroller is anonymous by design: it has no accounts, no sessions, no
 * credentials and no cookies belonging to a user. Every network entry point is
 * gated by the daily budget, and when the budget is spent nothing social opens.
 */
class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = AppRepository(application)
    private val updateManager = UpdateManager(application)
    private val userAgent = defaultUserAgent(application)

    private var resolver: LinkResolver? = null
    private var resolverUsesPublicResolvers: Boolean? = null

    val settings: StateFlow<AppSettings> = repository.settings.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        AppSettings(),
    )
    val links: StateFlow<List<SavedLink>> = repository.links.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        emptyList(),
    )
    val usage: StateFlow<UsageState> = repository.usage.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        UsageState(),
    )

    private val _dataReady = MutableStateFlow(false)
    val dataReady: StateFlow<Boolean> = _dataReady.asStateFlow()

    private val _locked = MutableStateFlow(false)
    val locked: StateFlow<Boolean> = _locked.asStateFlow()

    private val _messages = MutableSharedFlow<Int>(extraBufferCapacity = 8)
    val messages = _messages

    private val _pendingViewer = MutableStateFlow<String?>(null)
    val pendingViewer = _pendingViewer.asStateFlow()

    private val _activeViewerUrl = MutableStateFlow<String?>(null)
    val activeViewerUrl = _activeViewerUrl.asStateFlow()

    private val _externalLaunch = MutableStateFlow(false)

    private val _pendingLock = MutableStateFlow<SocialNetwork?>(null)
    val pendingLock = _pendingLock.asStateFlow()

    private val _updateState = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val updateState: StateFlow<UpdateState> = _updateState.asStateFlow()

    private var lastIntentSignature: String? = null
    private var pendingExternalLink: PendingExternalLink? = null

    private data class PendingExternalLink(val url: String, val source: String)

    init {
        viewModelScope.launch {
            val initialSettings = repository.settings.first()
            if (initialSettings.migrationVersion < SessionCleanup.TARGET_VERSION) {
                runCatching { SessionCleanup.run(getApplication(), repository) }
                repository.updateSettings {
                    it.copy(migrationVersion = SessionCleanup.TARGET_VERSION)
                }
            }
            repository.links.first()
            repository.usage.first()
            _locked.value = initialSettings.hasPin() && initialSettings.appLock
            _dataReady.value = true
            pendingExternalLink?.let { link ->
                pendingExternalLink = null
                routeExternalLinkNow(link.url, link.source)
            }
            if (initialSettings.autoUpdate) checkForUpdates(manual = false)
        }
    }

    fun consumePendingViewer() {
        _pendingViewer.value = null
    }

    fun consumePendingLock() {
        _pendingLock.value = null
    }

    fun closeViewer() {
        _activeViewerUrl.value = null
    }

    // ---- budget -----------------------------------------------------------

    fun budgetMillis(network: SocialNetwork): Long =
        settings.value.limitFor(network) * 60_000L

    fun usedToday(network: SocialNetwork): Long {
        val state = usage.value
        return if (state.date == LocalDate.now().toString()) state.usedMillis(network) else 0L
    }

    fun remainingMillis(network: SocialNetwork): Long =
        (budgetMillis(network) - usedToday(network)).coerceAtLeast(0L)

    fun isBlocked(network: SocialNetwork): Boolean {
        if (!settings.value.hardLimits) return false
        return usedToday(network) >= budgetMillis(network)
    }

    /** Returns true when the network is closed for today and nothing must open. */
    private fun blockIfNeeded(network: SocialNetwork?): Boolean {
        if (network == null || !isBlocked(network)) return false
        _pendingLock.value = network
        emitMessage(R.string.blocked_nothing_opens)
        return true
    }

    // ---- entry points -----------------------------------------------------

    fun openViewer(url: String, source: String = "received", external: Boolean = false) {
        val parsed = LinkParser.parse(url)
        if (parsed == null) {
            emitMessage(R.string.invalid_link)
            return
        }
        if (blockIfNeeded(parsed.network)) return
        _externalLaunch.value = external
        _activeViewerUrl.value = parsed.url
        _pendingViewer.value = parsed.url
        viewModelScope.launch {
            repository.addLink(
                SavedLink(url = parsed.url, network = parsed.network, source = source),
            )
        }
    }

    fun openSavedLink(link: SavedLink) {
        if (blockIfNeeded(link.network)) return
        _externalLaunch.value = false
        _activeViewerUrl.value = link.url
        _pendingViewer.value = link.url
    }

    /**
     * Opens a link in a browser tab. This is the only path that can show
     * something behind a login, and the session belongs to the user's own
     * browser, never to No-Scroller.
     */
    fun openInBrowser(network: SocialNetwork, url: String) {
        if (blockIfNeeded(network)) return
        val current = settings.value
        val opened = TabLauncher.open(
            context = getApplication(),
            url = url,
            network = network,
            usedMillis = usedToday(network),
            budgetMillis = budgetMillis(network),
            hardLimits = current.hardLimits,
            notifications = current.notificationsEnabled,
            overlay = current.blockOverlayEnabled,
        )
        if (!opened) emitMessage(R.string.no_browser_available)
    }

    /** True when the viewer was opened by another app (WhatsApp, browser, share sheet). */
    fun consumeExternalLaunch(): Boolean {
        val external = _externalLaunch.value
        _externalLaunch.value = false
        return external
    }

    suspend fun resolveLink(url: String): LinkResolution = linkResolver().resolve(url)

    private fun linkResolver(): LinkResolver {
        val wantPublic = settings.value.publicResolvers
        val current = resolver
        if (current == null || resolverUsesPublicResolvers != wantPublic) {
            resolverUsesPublicResolvers = wantPublic
            resolver = LinkResolver(userAgent = userAgent, usePublicResolvers = wantPublic)
        }
        return resolver!!
    }

    // ---- usage ------------------------------------------------------------

    suspend fun setUsage(network: SocialNetwork, millis: Long) {
        repository.setUsed(network, LocalDate.now().toString(), millis)
    }

    fun recordUsage(network: SocialNetwork, millis: Long) {
        viewModelScope.launch {
            repository.setUsed(network, LocalDate.now().toString(), millis)
        }
    }

    // ---- settings ---------------------------------------------------------

    fun setLanguage(language: String) {
        viewModelScope.launch { repository.updateSettings { it.copy(language = language) } }
    }

    fun setThemeMode(themeMode: String) {
        viewModelScope.launch { repository.updateSettings { it.copy(themeMode = themeMode) } }
    }

    fun setLimit(network: SocialNetwork, minutes: Int) {
        viewModelScope.launch {
            repository.updateSettings { current ->
                current.copy(
                    limits = current.limits + (network.key to minutes.coerceIn(1, 240)),
                )
            }
        }
    }

    fun setHardLimits(enabled: Boolean) {
        viewModelScope.launch { repository.updateSettings { it.copy(hardLimits = enabled) } }
    }

    fun setPublicResolvers(enabled: Boolean) {
        viewModelScope.launch { repository.updateSettings { it.copy(publicResolvers = enabled) } }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(notificationsEnabled = enabled) }
        }
    }

    fun setBlockOverlayEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(blockOverlayEnabled = enabled) }
        }
    }

    fun setAutoUpdate(enabled: Boolean) {
        viewModelScope.launch { repository.updateSettings { it.copy(autoUpdate = enabled) } }
        if (enabled) checkForUpdates(manual = false)
    }

    fun checkForUpdates(manual: Boolean = false) {
        val current = _updateState.value
        if (current is UpdateState.Checking || current is UpdateState.Downloading) return
        viewModelScope.launch {
            _updateState.value = UpdateState.Checking
            when (val result = updateManager.check()) {
                is UpdateCheckResult.Available -> {
                    _updateState.value = UpdateState.Available(result.info)
                    if (manual) emitMessage(R.string.update_available)
                    downloadUpdate(result.info)
                }
                UpdateCheckResult.UpToDate -> {
                    _updateState.value = UpdateState.UpToDate
                    if (manual) emitMessage(R.string.update_up_to_date)
                }
                is UpdateCheckResult.Failed -> {
                    _updateState.value = UpdateState.Failed(
                        R.string.update_check_failed,
                        result.releaseUrl,
                    )
                    if (manual) emitMessage(R.string.update_check_failed)
                }
            }
        }
    }

    private fun downloadUpdate(info: UpdateInfo) {
        viewModelScope.launch {
            _updateState.value = UpdateState.Downloading(info, 0)
            val file = runCatching {
                updateManager.download(info) { progress ->
                    _updateState.value = UpdateState.Downloading(info, progress)
                }
            }.getOrNull()
            if (file == null) {
                _updateState.value = UpdateState.Failed(
                    R.string.update_download_failed,
                    info.releaseUrl,
                )
                return@launch
            }
            _updateState.value = when (updateManager.validate(file)) {
                UpdateManager.Validation.OK -> UpdateState.Ready(info, file)
                UpdateManager.Validation.SIGNATURE -> UpdateState.Failed(
                    R.string.update_signature_mismatch,
                    info.releaseUrl,
                )
                UpdateManager.Validation.INVALID -> UpdateState.Failed(
                    R.string.update_invalid_apk,
                    info.releaseUrl,
                )
                UpdateManager.Validation.OLDER -> UpdateState.Failed(
                    R.string.update_older_apk,
                    info.releaseUrl,
                )
            }
        }
    }

    fun installUpdate() {
        val ready = _updateState.value as? UpdateState.Ready ?: return
        when (updateManager.install(ready.file)) {
            InstallResult.STARTED -> Unit
            InstallResult.PERMISSION_REQUIRED -> emitMessage(R.string.update_allow_installs)
            InstallResult.NO_INSTALLER -> _updateState.value = UpdateState.Failed(
                R.string.update_no_installer,
                ready.info.releaseUrl,
            )
        }
    }

    fun dismissUpdate() {
        _updateState.value = UpdateState.Idle
    }

    fun openUpdateReleasePage() {
        val state = _updateState.value
        val url = when (state) {
            is UpdateState.Ready -> state.info.releaseUrl
            is UpdateState.Available -> state.info.releaseUrl
            is UpdateState.Failed -> state.releaseUrl
            else -> null
        } ?: return
        updateManager.openReleasePage(url)
    }

    fun dismissOnboarding() {
        viewModelScope.launch { repository.updateSettings { it.copy(onboardingDismissed = true) } }
    }

    // ---- PIN --------------------------------------------------------------

    fun verifyPin(pin: String): Boolean {
        val current = settings.value
        val salt = current.pinSalt ?: return false
        val hash = current.pinHash ?: return false
        return PinHasher.verify(pin, salt, hash)
    }

    fun setPin(pin: String) {
        val salt = PinHasher.newSalt()
        val hash = PinHasher.hash(pin, salt)
        viewModelScope.launch {
            repository.updateSettings {
                it.copy(pinSalt = salt, pinHash = hash)
            }
            emitMessage(R.string.pin_enabled)
        }
    }

    fun removePin() {
        viewModelScope.launch {
            repository.updateSettings {
                it.copy(pinSalt = null, pinHash = null, appLock = false)
            }
            emitMessage(R.string.pin_removed)
        }
    }

    fun setAppLock(enabled: Boolean) {
        viewModelScope.launch { repository.updateSettings { it.copy(appLock = enabled) } }
    }

    fun unlockApp(pin: String): Boolean {
        if (verifyPin(pin)) {
            _locked.value = false
            return true
        }
        emitMessage(R.string.wrong_pin)
        return false
    }

    // ---- links and data ---------------------------------------------------

    fun deleteLink(link: SavedLink) {
        viewModelScope.launch { repository.deleteLink(link.id) }
    }

    fun clearLinks() {
        viewModelScope.launch { repository.clearLinks() }
    }

    fun clearAllData() {
        viewModelScope.launch {
            runCatching { SessionCleanup.run(getApplication(), repository) }
            repository.clearAll()
            _activeViewerUrl.value = null
            _pendingViewer.value = null
            emitMessage(R.string.clear_data_done)
        }
    }

    // ---- intents ----------------------------------------------------------

    private fun routeExternalLink(rawUrl: String, source: String) {
        if (!_dataReady.value) {
            pendingExternalLink = PendingExternalLink(rawUrl, source)
            return
        }
        routeExternalLinkNow(rawUrl, source)
    }

    private fun routeExternalLinkNow(rawUrl: String, source: String) {
        val parsed = LinkParser.parse(rawUrl)
        if (parsed == null) {
            emitMessage(R.string.invalid_link)
            return
        }
        viewModelScope.launch {
            repository.addLink(
                SavedLink(url = parsed.url, network = parsed.network, source = source),
            )
        }
        val network = parsed.network
        if (network != null) {
            // Social links never reach the system browser behind the user's
            // back: they go to the single-post viewer, and when the budget is
            // spent they do not open at all.
            if (blockIfNeeded(network)) return
            _externalLaunch.value = true
            _activeViewerUrl.value = parsed.url
            _pendingViewer.value = parsed.url
        } else {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(parsed.url))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching {
                getApplication<Application>().startActivity(intent)
            }.onFailure {
                emitMessage(R.string.invalid_link)
            }
        }
    }

    fun handleIntent(intent: Intent?) {
        if (intent == null) return
        val text = intent.getStringExtra(Intent.EXTRA_TEXT)
        val signature = "${intent.action}|${intent.data}|$text"
        if (signature == lastIntentSignature) return
        lastIntentSignature = signature

        when (intent.action) {
            Intent.ACTION_VIEW -> {
                val url = intent.dataString
                if (url.isNullOrBlank()) {
                    emitMessage(R.string.invalid_link)
                } else {
                    routeExternalLink(url, source = "received")
                }
            }
            Intent.ACTION_SEND -> {
                val url = text?.let(LinkParser::extractUrl)
                if (url.isNullOrBlank()) {
                    emitMessage(R.string.no_url_found)
                } else {
                    routeExternalLink(url, source = "shared")
                }
            }
        }
    }

    fun emitMessage(@StringRes message: Int) {
        _messages.tryEmit(message)
    }
}
