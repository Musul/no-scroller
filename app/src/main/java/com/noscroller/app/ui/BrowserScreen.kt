package com.noscroller.app.ui

import android.view.MotionEvent
import android.view.ViewTreeObserver
import android.webkit.WebView
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.noscroller.app.MainViewModel
import com.noscroller.app.R
import com.noscroller.app.data.Account
import com.noscroller.app.data.SocialNetwork
import com.noscroller.app.usage.UsageTracker
import com.noscroller.app.web.AllowAllPolicy
import com.noscroller.app.web.SessionManager
import com.noscroller.app.web.configureWebView
import com.noscroller.app.web.dismissChromeOverlays
import com.noscroller.app.web.injectVideoFullscreenButtons
import com.noscroller.app.web.loadAfterLayout
import kotlinx.coroutines.delay
import java.time.LocalDate

@Composable
fun BrowserScreen(
    network: SocialNetwork,
    accountId: String,
    vm: MainViewModel,
    onBack: () -> Unit,
    onSwitchAccount: (Account) -> Unit,
    onManageAccounts: () -> Unit,
    onOpenInbox: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    val account = accounts.firstOrNull { it.id == accountId }

    if (account == null) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.account_deleted))
                Spacer(Modifier.height(12.dp))
                Button(onClick = onBack) { Text(stringResource(R.string.back)) }
            }
        }
        return
    }

    val budgetMillis = settings.limitFor(network) * 60_000L
    val today = remember { LocalDate.now().toString() }
    val initialUsed = remember(account.id, today) { vm.usedToday(network) }
    val tracker = remember(account.id, budgetMillis, today) {
        UsageTracker(
            network = network,
            budgetMillis = budgetMillis,
            initialUsedMillis = initialUsed,
            idleMillis = settings.idleSeconds * 1_000L,
            recordUsage = vm::recordUsage,
        )
    }
    val hardBlocked = settings.hardLimits && tracker.blocked

    var browserUrl by remember(account.id) {
        mutableStateOf(vm.consumeActiveBrowserUrl() ?: network.homeUrl)
    }
    val requestedUrl by vm.activeBrowserUrl.collectAsStateWithLifecycle()
    val webView = remember(account.id) {
        WebView(context).apply {
            layoutParams = android.view.ViewGroup.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
            )
        }
    }
    var progress by remember { mutableIntStateOf(0) }
    var menuOpen by remember { mutableStateOf(false) }
    var pageError by remember { mutableStateOf(false) }

    BackHandler {
        if (webView.canGoBack()) webView.goBack() else onBack()
    }

    DisposableEffect(webView, account.id) {
        configureWebView(
            webView = webView,
            account = account,
            desktopMode = false,
            tracking = { tracker.markActivity() },
            policy = AllowAllPolicy,
            onPageStarted = {
                progress = 0
                pageError = false
            },
            onPageFinished = {
                progress = 100
                vm.ensureLoggedIn(account)
                injectVideoFullscreenButtons(webView)
            },
            onBlocked = {
                Toast.makeText(context, R.string.external_link_blocked, Toast.LENGTH_SHORT).show()
            },
            onError = { pageError = true },
            onProgress = { progress = it },
        )
        val scrollListener = ViewTreeObserver.OnScrollChangedListener {
            tracker.markActivity()
        }
        webView.viewTreeObserver.addOnScrollChangedListener(scrollListener)
        webView.setOnTouchListener { _, event: MotionEvent ->
            if (event.action == MotionEvent.ACTION_DOWN || event.action == MotionEvent.ACTION_MOVE) {
                tracker.markActivity()
            }
            false
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    tracker.setResumed(true)
                    webView.onResume()
                }
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    tracker.setResumed(false)
                    webView.onPause()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        tracker.setResumed(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            webView.viewTreeObserver.removeOnScrollChangedListener(scrollListener)
            webView.setOnTouchListener(null)
            tracker.setResumed(false)
            tracker.persistNow()
            vm.snapshotAccount(account)
            webView.dismissChromeOverlays()
            (webView.parent as? android.view.ViewGroup)?.removeView(webView)
            webView.stopLoading()
            webView.destroy()
        }
    }

    LaunchedEffect(webView, account.id, browserUrl) {
        if (!SessionManager.profilesSupported()) {
            SessionManager.restoreFallback(context, account)
        }
        if (hardBlocked) {
            webView.loadUrl("about:blank")
        } else {
            webView.loadAfterLayout(browserUrl)
        }
    }

    // The browser route is reused for the same account. When the viewer asks
    // for a different post/profile after the browser is already open, consume
    // the new URL and navigate instead of keeping the first page forever.
    LaunchedEffect(requestedUrl) {
        val target = vm.consumeActiveBrowserUrl() ?: return@LaunchedEffect
        if (target != browserUrl) {
            browserUrl = target
        }
    }

    LaunchedEffect(tracker) {
        while (true) {
            delay(1_000)
            tracker.tick()
        }
    }

    LaunchedEffect(hardBlocked) {
        if (hardBlocked) {
            tracker.persistNow()
            webView.stopLoading()
            webView.loadUrl("about:blank")
            webView.onPause()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding(),
    ) {
        BrowserTopBar(
            network = network,
            account = account,
            accounts = accounts.filter { it.network == network },
            remainingMillis = tracker.remainingMillis,
            budgetMillis = budgetMillis,
            running = tracker.running,
            blocked = tracker.blocked,
            onBack = onBack,
            onReload = {
                pageError = false
                webView.reload()
            },
            onSwitchAccount = onSwitchAccount,
            onManageAccounts = onManageAccounts,
            menuOpen = menuOpen,
            onMenuOpenChange = { menuOpen = it },
        )

        if (progress in 1..99) {
            LinearProgressIndicator(
                progress = { progress / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp),
            )
        }

        if (!settings.hardLimits && tracker.blocked) {
            ExpressiveCard(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                border = BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.error.copy(alpha = 0.35f),
                ),
            ) {
                Text(
                    text = stringResource(R.string.soft_limit_banner),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                )
            }
        }

        if (pageError) {
            ExpressiveCard(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                border = BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.error.copy(alpha = 0.35f),
                ),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.no_internet),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = {
                            pageError = false
                            webView.reload()
                        },
                    ) {
                        Text(stringResource(R.string.retry))
                    }
                }
            }
        }

        Box(modifier = Modifier.weight(1f)) {
            AndroidView(
                factory = { webView },
                modifier = Modifier.fillMaxSize(),
            )

            if (hardBlocked) {
                LimitReachedOverlay(
                    network = network,
                    limitMinutes = settings.limitFor(network),
                    onBackHome = onBack,
                    onOpenInbox = onOpenInbox,
                )
            }
        }
    }
}

@Composable
private fun BrowserTopBar(
    network: SocialNetwork,
    account: Account,
    accounts: List<Account>,
    remainingMillis: Long,
    budgetMillis: Long,
    running: Boolean,
    blocked: Boolean,
    onBack: () -> Unit,
    onReload: () -> Unit,
    onSwitchAccount: (Account) -> Unit,
    onManageAccounts: () -> Unit,
    menuOpen: Boolean,
    onMenuOpenChange: (Boolean) -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp),
        tonalElevation = 2.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(64.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilledTonalIconButton(
                onClick = onBack,
                shape = CircleShape,
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
            ) {
                Icon(Icons.Default.ArrowBack, contentDescription = stringResource(R.string.back))
            }
            NetworkBadge(network, 36)
            Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = networkDisplayName(network),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = account.label,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            TimerPill(
                remainingMillis = remainingMillis,
                progress = if (budgetMillis > 0) {
                    remainingMillis.toFloat() / budgetMillis.toFloat()
                } else {
                    0f
                },
                running = running,
                blocked = blocked,
            )

            Box {
                FilledTonalIconButton(
                    onClick = { onMenuOpenChange(true) },
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                ) {
                    Icon(Icons.Default.MoreVert, contentDescription = null)
                }
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { onMenuOpenChange(false) },
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.reload)) },
                        onClick = {
                            onMenuOpenChange(false)
                            onReload()
                        },
                    )
                    HorizontalDivider()
                    Text(
                        text = stringResource(R.string.switch_account),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                    accounts.forEach { candidate ->
                        DropdownMenuItem(
                            text = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = candidate.label,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (candidate.id == account.id) {
                                        Text(
                                            text = "✓",
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                            },
                            onClick = {
                                onMenuOpenChange(false)
                                if (candidate.id != account.id) onSwitchAccount(candidate)
                            },
                        )
                    }
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.manage_accounts)) },
                        onClick = {
                            onMenuOpenChange(false)
                            onManageAccounts()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun TimerPill(
    remainingMillis: Long,
    progress: Float,
    running: Boolean,
    blocked: Boolean,
) {
    val container = when {
        blocked -> MaterialTheme.colorScheme.errorContainer
        running -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val content = when {
        blocked -> MaterialTheme.colorScheme.onErrorContainer
        running -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        color = container,
        contentColor = content,
        shape = CircleShape,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Box(
                modifier = Modifier.size(22.dp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier.size(22.dp),
                    strokeWidth = 2.dp,
                    color = content,
                    trackColor = content.copy(alpha = 0.18f),
                )
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .background(content, CircleShape),
                )
            }
            AnimatedContent(
                targetState = formatClock(remainingMillis),
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "timer",
            ) { value ->
                Text(
                    text = value,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = content,
                )
            }
        }
    }
}

@Composable
private fun LimitReachedOverlay(
    network: SocialNetwork,
    limitMinutes: Int,
    onBackHome: () -> Unit,
    onOpenInbox: () -> Unit,
) {
    ExpressiveBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(28.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            NetworkBadge(network, 72)
            Spacer(Modifier.height(22.dp))
            Text(
                text = stringResource(R.string.limit_screen_title, networkDisplayName(network)),
                style = MaterialTheme.typography.headlineMedium,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.limit_screen_body, limitMinutes),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.limit_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            Spacer(Modifier.height(26.dp))
            ExpressiveButton(
                text = stringResource(R.string.back_home),
                onClick = onBackHome,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            ExpressiveOutlinedButton(
                text = stringResource(R.string.saved_links),
                onClick = onOpenInbox,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
