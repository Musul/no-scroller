package com.noscroller.app.ui

import android.content.Intent
import android.net.Uri
import android.webkit.WebView
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.noscroller.app.MainViewModel
import com.noscroller.app.R
import com.noscroller.app.data.Account
import com.noscroller.app.web.AllowAllPolicy
import com.noscroller.app.web.SessionManager
import com.noscroller.app.data.SocialNetwork
import com.noscroller.app.web.configureWebView
import com.noscroller.app.web.dismissTikTokAppPrompt
import com.noscroller.app.web.fillCredentials
import com.noscroller.app.web.loadAfterLayout
import kotlinx.coroutines.launch

@Composable
fun LoginScreen(
    account: Account,
    vm: MainViewModel,
    onBack: () -> Unit,
    onSaved: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    var desktopMode by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var progress by remember { mutableIntStateOf(0) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var showNoSessionDialog by remember { mutableStateOf(false) }
    var authErrorCode by remember { mutableStateOf<String?>(null) }

    val credentials = remember(account.id) { vm.getCredentials(account.id) }
    val webView = remember(desktopMode) {
        WebView(context).apply {
            layoutParams = android.view.ViewGroup.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
            )
        }
    }
    val initialUrl = account.network.loginUrl

    BackHandler {
        if (webView.canGoBack()) webView.goBack() else onBack()
    }

    DisposableEffect(webView) {
        configureWebView(
            webView = webView,
            account = account,
            desktopMode = desktopMode,
            tracking = null,
            policy = AllowAllPolicy,
            onPageStarted = { url ->
                loading = true
                errorText = null
                if (account.network == SocialNetwork.INSTAGRAM) {
                    authErrorCode = instagramAuthErrorCode(url)
                }
            },
            onPageFinished = { url ->
                loading = false
                progress = 100
                if (account.network == SocialNetwork.INSTAGRAM) {
                    authErrorCode = instagramAuthErrorCode(url)
                }
                if (account.network == SocialNetwork.TIKTOK) {
                    dismissTikTokAppPrompt(webView)
                }
            },
            onBlocked = {
                Toast.makeText(context, R.string.external_link_blocked, Toast.LENGTH_SHORT).show()
            },
            onError = { message ->
                loading = false
                errorText = message
            },
            onProgress = { progress = it },
        )
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> webView.onPause()
                Lifecycle.Event.ON_RESUME -> webView.onResume()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            (webView.parent as? android.view.ViewGroup)?.removeView(webView)
            webView.stopLoading()
            webView.destroy()
        }
    }

    LaunchedEffect(webView) {
        if (!SessionManager.profilesSupported()) {
            SessionManager.restoreFallback(context, account)
        }
        webView.loadAfterLayout(initialUrl)
    }

    fun saveSession() {
        scope.launch {
            vm.markLoggedIn(account.id, true)
            SessionManager.snapshotFallback(context, account)
            vm.emitMessage(R.string.session_saved)
            onSaved()
        }
    }

    ExpressiveBackground {
        Column(modifier = Modifier.fillMaxSize()) {
            ScreenTopBar(
                title = stringResource(R.string.login_title, networkDisplayName(account.network)),
                subtitle = networkDisplayName(account.network),
                onBack = onBack,
                actions = {
                    ExpressiveChip(
                        label = stringResource(R.string.desktop_mode),
                        selected = desktopMode,
                        onClick = { desktopMode = !desktopMode },
                    )
                },
            )

            if (loading) {
                LinearProgressIndicator(
                    progress = { progress / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(androidx.compose.foundation.shape.CircleShape),
                )
            }

            errorText?.let {
                ExpressiveCard(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.error.copy(alpha = 0.35f),
                    ),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.network_unavailable),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { webView.reload() }) {
                            Text(stringResource(R.string.retry))
                        }
                    }
                }
            }

            if (account.network == SocialNetwork.INSTAGRAM) {
                authErrorCode?.let { code ->
                    ExpressiveCard(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.error.copy(alpha = 0.35f),
                        ),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.instagram_login_blocked_title),
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                text = stringResource(R.string.instagram_login_blocked_body, code),
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                TextButton(
                                    onClick = {
                                        runCatching {
                                            context.startActivity(
                                                Intent(
                                                    Intent.ACTION_VIEW,
                                                    Uri.parse("https://www.instagram.com/"),
                                                )
                                            )
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(
                                        text = stringResource(R.string.open_in_browser),
                                        style = MaterialTheme.typography.labelSmall,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                                TextButton(
                                    onClick = {
                                        scope.launch {
                                            SessionManager.clearSession(account)
                                            authErrorCode = null
                                            webView.clearCache(true)
                                            webView.clearFormData()
                                            webView.clearHistory()
                                            webView.loadUrl(initialUrl)
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(
                                        text = stringResource(R.string.clear_session_retry),
                                        style = MaterialTheme.typography.labelSmall,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                                TextButton(
                                    onClick = {
                                        authErrorCode = null
                                        webView.reload()
                                    },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(
                                        text = stringResource(R.string.retry),
                                        style = MaterialTheme.typography.labelSmall,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(26.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest),
            ) {
                key(webView) {
                    AndroidView(
                        factory = { webView },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = androidx.compose.foundation.shape.RoundedCornerShape(
                    topStart = 28.dp,
                    topEnd = 28.dp,
                ),
                tonalElevation = 2.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    Text(
                        text = stringResource(R.string.login_help),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = stringResource(R.string.login_blank_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (credentials != null &&
                            (credentials.username.isNotBlank() || credentials.password.isNotBlank())
                        ) {
                            ExpressiveOutlinedButton(
                                text = stringResource(R.string.fill_saved_login),
                                onClick = {
                                    fillCredentials(webView, credentials) { filled ->
                                        vm.emitMessage(
                                            if (filled) R.string.credentials_filled
                                            else R.string.credentials_not_filled
                                        )
                                    }
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        ExpressiveButton(
                            text = stringResource(R.string.save_session),
                            onClick = {
                                scope.launch {
                                    if (SessionManager.hasSession(account)) {
                                        saveSession()
                                    } else {
                                        showNoSessionDialog = true
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }

    if (showNoSessionDialog) {
        AlertDialog(
            onDismissRequest = { showNoSessionDialog = false },
            title = { Text(stringResource(R.string.save_session)) },
            text = { Text(stringResource(R.string.no_session_detected)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showNoSessionDialog = false
                        saveSession()
                    },
                ) {
                    Text(stringResource(R.string.save_anyway))
                }
            },
            dismissButton = {
                TextButton(onClick = { showNoSessionDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

private fun instagramAuthErrorCode(url: String): String? {
    val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return null
    val host = uri.host?.lowercase().orEmpty()
    if (host != "instagram.com" && !host.endsWith(".instagram.com")) return null
    val path = uri.path.orEmpty()
    if (path.startsWith("/challenge")) return "challenge"
    return uri.getQueryParameter("e")?.takeIf { it.isNotBlank() }
}
