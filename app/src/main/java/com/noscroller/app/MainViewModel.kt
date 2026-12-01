package com.noscroller.app

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.noscroller.app.data.Account
import com.noscroller.app.data.AppRepository
import com.noscroller.app.data.AppSettings
import com.noscroller.app.data.CredentialVault
import com.noscroller.app.data.PinHasher
import com.noscroller.app.data.SavedLink
import com.noscroller.app.data.SocialNetwork
import com.noscroller.app.data.UsageState
import com.noscroller.app.links.LinkParser
import com.noscroller.app.links.LinkResolution
import com.noscroller.app.links.LinkResolver
import com.noscroller.app.updates.InstallResult
import com.noscroller.app.updates.UpdateCheckResult
import com.noscroller.app.updates.UpdateInfo
import com.noscroller.app.updates.UpdateManager
import com.noscroller.app.web.CookieSnapshots
import com.noscroller.app.web.SessionManager
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.time.LocalDate

data class BrowserLaunch(
    val network: SocialNetwork,
    val accountId: String?,
    val initialUrl: String? = null,
)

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

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = AppRepository(application)
    private val vault = CredentialVault(application)
    private val cookieSnapshots = CookieSnapshots(application)
    private val updateManager = UpdateManager(application)

    val settings: StateFlow<AppSettings> = repository.settings.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        AppSettings(),
    )
    val accounts: StateFlow<List<Account>> = repository.accounts.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        emptyList(),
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

    private val _pendingBrowser = MutableStateFlow<BrowserLaunch?>(null)
    val pendingBrowser = _pendingBrowser.asStateFlow()

    private val _activeBrowserUrl = MutableStateFlow<String?>(null)
    val activeBrowserUrl = _activeBrowserUrl.asStateFlow()

    private val _updateState = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val updateState: StateFlow<UpdateState> = _updateState.asStateFlow()

    private var lastIntentSignature: String? = null
    private var pendingExternalLink: PendingExternalLink? = null

    private data class PendingExternalLink(val url: String, val source: String)

    init {
        viewModelScope.launch {
            val initialSettings = repository.settings.first()
            val initialAccounts = repository.accounts.first()
            repository.links.first()
            repository.usage.first()
            _locked.value = initialSettings.hasPin() && initialSettings.appLock
            // The eager accounts StateFlow can lag behind the disk snapshot.
            // Give it a moment before routing a link that needs an account.
            if (initialAccounts.isNotEmpty()) {
                withTimeoutOrNull(1_500) {
                    accounts.first { it.isNotEmpty() }
                }
            }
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

    fun consumePendingBrowser() {
        _pendingBrowser.value = null
    }

    fun consumeActiveBrowserUrl(): String? {
        val value = _activeBrowserUrl.value
        _activeBrowserUrl.value = null
        return value
    }

    fun closeViewer() {
        _activeViewerUrl.value = null
    }

    fun openViewer(url: String, source: String = "received", external: Boolean = false) {
        val parsed = LinkParser.parse(url)
        if (parsed == null) {
            emitMessage(R.string.invalid_link)
            return
        }
        _externalLaunch.value = external
        _activeViewerUrl.value = parsed.url
        _pendingViewer.value = parsed.url
        viewModelScope.launch {
            repository.addLink(
                SavedLink(
                    url = parsed.url,
                    network = parsed.network,
                    source = source,
                )
            )
        }
    }

    fun openSavedLink(link: SavedLink) {
        _externalLaunch.value = false
        _activeViewerUrl.value = link.url
        _pendingViewer.value = link.url
    }

    /** True when the viewer was opened by another app (WhatsApp, browser, share sheet). */
    fun consumeExternalLaunch(): Boolean {
        val external = _externalLaunch.value
        _externalLaunch.value = false
        return external
    }

    fun launchBrowser(
        network: SocialNetwork,
        url: String? = null,
        external: Boolean = false,
    ) {
        val account = accountFor(network)
        if (account == null) {
            // No session for this network: send the user to Accounts. The
            // external flag is not kept, so a later internal browser visit
            // does not accidentally close the app.
            _externalLaunch.value = false
            emitMessage(R.string.no_accounts)
            _pendingBrowser.value = BrowserLaunch(network, null, url)
            return
        }
        _externalLaunch.value = external
        _activeBrowserUrl.value = url
        _pendingBrowser.value = BrowserLaunch(network, account.id, url)
    }

    fun switchAccount(network: SocialNetwork, account: Account) {
        _activeBrowserUrl.value = null
        _pendingBrowser.value = BrowserLaunch(network, account.id, null)
    }

    fun accountFor(network: SocialNetwork): Account? {
        val all = accounts.value.filter { it.network == network }
        return all.firstOrNull { it.isDefault } ?: all.firstOrNull()
    }

    fun accountById(id: String?): Account? = accounts.value.firstOrNull { it.id == id }

    fun accountsFor(network: SocialNetwork): List<Account> =
        accounts.value.filter { it.network == network }

    suspend fun resolveLink(url: String): LinkResolution {
        val network = LinkParser.networkFor(url)
        val account = network?.let { accountFor(it) }
        val resolver = LinkResolver(
            cookieProvider = { cookieNetwork, requestUrl ->
                SessionManager.cookiesFor(
                    account?.takeIf { it.network == cookieNetwork },
                    requestUrl,
                )
            },
            usePublicResolvers = settings.value.publicResolvers,
        )
        return resolver.resolve(url)
    }

    suspend fun addAccount(
        network: SocialNetwork,
        label: String,
        username: String,
        password: String,
        saveCredentials: Boolean,
    ): Account? {
        val cleanLabel = label.trim()
        if (cleanLabel.isBlank()) {
            emitMessage(R.string.account_label_required)
            return null
        }
        if (accounts.value.any { it.network == network && it.label.equals(cleanLabel, ignoreCase = true) }) {
            emitMessage(R.string.account_exists)
            return null
        }
        val isFirst = accounts.value.none { it.network == network }
        val account = Account(
            network = network,
            label = cleanLabel,
            isDefault = isFirst,
        )
        repository.upsertAccount(account)
        if (saveCredentials && (username.isNotBlank() || password.isNotBlank())) {
            vault.save(account.id, username, password)
        }
        return account
    }

    suspend fun deleteAccount(account: Account) {
        SessionManager.clearProfile(account)
        cookieSnapshots.clear(account)
        vault.delete(account.id)
        repository.deleteAccount(account.id)
    }

    fun setDefaultAccount(account: Account) {
        viewModelScope.launch {
            repository.setDefaultAccount(account.id)
            emitMessage(R.string.default_updated)
        }
    }

    fun markLoggedIn(accountId: String, loggedIn: Boolean) {
        viewModelScope.launch {
            repository.updateAccount(accountId) { it.copy(loggedIn = loggedIn) }
        }
    }

    fun clearSession(account: Account) {
        viewModelScope.launch {
            SessionManager.clearSession(account)
            cookieSnapshots.clear(account)
            repository.updateAccount(account.id) { it.copy(loggedIn = false) }
            emitMessage(R.string.session_cleared)
        }
    }

    fun ensureLoggedIn(account: Account) {
        if (account.loggedIn) return
        viewModelScope.launch {
            if (SessionManager.hasSession(account)) {
                repository.updateAccount(account.id) { it.copy(loggedIn = true) }
            }
        }
    }

    fun saveCredentials(accountId: String, username: String, password: String): Boolean {
        return vault.save(accountId, username, password)
    }

    fun getCredentials(accountId: String): com.noscroller.app.data.SavedCredentials? = vault.load(accountId)

    fun hasCredentials(accountId: String): Boolean = vault.has(accountId)

    fun setLanguage(language: String) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(language = language) }
        }
    }

    fun setThemeMode(themeMode: String) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(themeMode = themeMode) }
        }
    }

    fun setLimit(network: SocialNetwork, minutes: Int) {
        viewModelScope.launch {
            repository.updateSettings { settings ->
                settings.copy(
                    limits = settings.limits + (network.key to minutes.coerceIn(1, 240)),
                )
            }
        }
    }

    fun setHardLimits(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(hardLimits = enabled) }
        }
    }

    fun setIdleSeconds(seconds: Int) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(idleSeconds = seconds.coerceIn(5, 90)) }
        }
    }

    fun setPublicResolvers(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(publicResolvers = enabled) }
        }
    }

    fun setAutoUpdate(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateSettings { it.copy(autoUpdate = enabled) }
        }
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
        val url = when (val state = _updateState.value) {
            is UpdateState.Ready -> state.info.releaseUrl
            is UpdateState.Available -> state.info.releaseUrl
            is UpdateState.Failed -> state.releaseUrl
            else -> null
        } ?: return
        updateManager.openReleasePage(url)
    }

    fun dismissOnboarding() {
        viewModelScope.launch {
            repository.updateSettings { it.copy(onboardingDismissed = true) }
        }
    }

    suspend fun setUsage(network: SocialNetwork, millis: Long) {
        repository.setUsed(network, LocalDate.now().toString(), millis)
    }

    fun recordUsage(network: SocialNetwork, millis: Long) {
        viewModelScope.launch {
            repository.setUsed(network, LocalDate.now().toString(), millis)
        }
    }

    fun snapshotAccount(account: Account) {
        viewModelScope.launch {
            SessionManager.snapshotFallback(getApplication(), account)
        }
    }

    fun usedToday(network: SocialNetwork): Long {
        val state = usage.value
        return if (state.date == LocalDate.now().toString()) state.usedMillis(network) else 0L
    }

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
        viewModelScope.launch {
            repository.updateSettings { it.copy(appLock = enabled) }
        }
    }

    fun unlockApp(pin: String): Boolean {
        if (verifyPin(pin)) {
            _locked.value = false
            return true
        }
        emitMessage(R.string.wrong_pin)
        return false
    }

    fun deleteLink(link: SavedLink) {
        viewModelScope.launch {
            repository.deleteLink(link.id)
        }
    }

    fun clearLinks() {
        viewModelScope.launch {
            repository.clearLinks()
        }
    }

    fun clearAllData() {
        viewModelScope.launch {
            SessionManager.clearAllProfiles(accounts.value)
            cookieSnapshots.clearAll()
            vault.clear()
            repository.clearAll()
            _activeViewerUrl.value = null
            _pendingViewer.value = null
            _pendingBrowser.value = null
            _activeBrowserUrl.value = null
            emitMessage(R.string.clear_data_done)
        }
    }

    /**
     * Links received from other apps go straight to the timed browser, where
     * the real social site renders natively (comments, carousels, login walls
     * and all). The clean single-post viewer remains available for links the
     * user pastes or opens from the in-app inbox.
     */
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
                SavedLink(
                    url = parsed.url,
                    network = parsed.network,
                    source = source,
                )
            )
        }
        val network = parsed.network
        if (network != null) {
            launchBrowser(network, parsed.url, external = true)
        } else {
            // Non-social links have no network timer. Keep the system browser.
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
