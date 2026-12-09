@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.noscroller.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.noscroller.app.MainViewModel
import com.noscroller.app.R
import com.noscroller.app.data.SocialNetwork
import com.noscroller.app.links.LinkParser
import com.noscroller.app.links.LinkResolution
import com.noscroller.app.usage.UsageTracker
import com.noscroller.app.web.NoLoginPolicy
import com.noscroller.app.web.SinglePostPolicy
import com.noscroller.app.web.configureWebView
import com.noscroller.app.web.defaultUserAgent
import com.noscroller.app.web.dismissChromeOverlays
import com.noscroller.app.web.exitFullscreenMedia
import com.noscroller.app.web.injectCleanView
import com.noscroller.app.web.injectFullscreenMedia
import com.noscroller.app.web.loadAfterLayout
import com.noscroller.app.web.probeFullscreenMedia
import com.noscroller.app.web.probePageContent
import com.noscroller.app.web.probePageVideo
import com.noscroller.app.web.setFullscreenMediaFit
import kotlinx.coroutines.delay

@Composable
fun ViewerScreen(
    vm: MainViewModel,
    onBack: () -> Unit,
    onOpenInBrowser: (SocialNetwork, String) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    val urlState by vm.activeViewerUrl.collectAsStateWithLifecycle()
    if (urlState.isNullOrBlank()) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val url = requireNotNull(urlState)

    var resolution by remember(url) { mutableStateOf<LinkResolution?>(null) }
    var loading by remember(url) { mutableStateOf(true) }
    var retryToken by remember(url) { mutableIntStateOf(0) }
    var showCleanWeb by remember(url) { mutableStateOf(false) }
    var cleanWebUrl by remember(url) { mutableStateOf(url) }
    var cleanWebSource by remember(url) { mutableStateOf(url) }
    var cleanWebFullscreen by remember(url) { mutableStateOf(true) }
    var cleanWebFallback by remember(url) { mutableStateOf<String?>(null) }
    var showPostDetails by remember(url) { mutableStateOf(false) }
    var fallbackUrl by remember(url) { mutableStateOf<String?>(null) }
    var autoFallbackDone by remember(url) { mutableStateOf(false) }

    val network = remember(url) {
        LinkParser.networkFor(url)
    }

    // Time spent reading a single post counts against the network's budget, so
    // the viewer cannot become a way around the daily limit.
    val tracker = remember(url, network) {
        network?.let {
            UsageTracker(
                network = it,
                budgetMillis = vm.budgetMillis(it),
                initialUsedMillis = vm.usedToday(it),
                recordUsage = vm::recordUsage,
            )
        }
    }

    // Only a post that is actually on screen counts against the budget. Error
    // and "not a single post" screens are free, otherwise a mistyped link would
    // eat the daily limit.
    val counting = resolution is LinkResolution.Video ||
        resolution is LinkResolution.Post ||
        resolution is LinkResolution.Web

    LaunchedEffect(tracker) {
        while (true) {
            delay(1_000L)
            tracker?.tick()
        }
    }

    DisposableEffect(lifecycleOwner, tracker, counting) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> if (counting) tracker?.start()
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> tracker?.stop()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (counting && lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            tracker?.start()
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            tracker?.stop()
        }
    }

    if (settings.hardLimits && tracker?.blocked == true && network != null) {
        LockedScreen(
            network = network,
            limitMinutes = settings.limitFor(network),
            onBackHome = onBack,
        )
        return
    }

    LaunchedEffect(url, retryToken) {
        loading = true
        showCleanWeb = false
        resolution = vm.resolveLink(url)
        loading = false
    }

    fun copyLink() {
        val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        manager.setPrimaryClip(ClipData.newPlainText("link", url))
        Toast.makeText(context, R.string.copied, Toast.LENGTH_SHORT).show()
    }

    fun openCleanWeb(
        targetUrl: String,
        sourceUrl: String,
        fullscreen: Boolean = true,
        fallbackUrl: String? = null,
    ) {
        cleanWebUrl = targetUrl
        cleanWebSource = sourceUrl
        cleanWebFullscreen = fullscreen
        cleanWebFallback = fallbackUrl
        showCleanWeb = true
    }

    LaunchedEffect(fallbackUrl) {
        val target = fallbackUrl ?: return@LaunchedEffect
        fallbackUrl = null
        vm.emitMessage(R.string.opening_browser_tab)
        val fallbackNetwork = LinkParser.networkFor(target) ?: network
        if (fallbackNetwork != null) {
            onOpenInBrowser(fallbackNetwork, target)
        } else {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(target)))
            }
        }
    }

    if (showCleanWeb) {
        CleanPostScreen(
            startUrl = cleanWebUrl,
            sourceUrl = cleanWebSource,
            network = network,
            onClose = { showCleanWeb = false },
            onOpenInBrowser = { n, target -> onOpenInBrowser(n, target) },
            onFallback = { target -> fallbackUrl = target },
            startFullscreen = cleanWebFullscreen,
            fallbackUrl = cleanWebFallback,
        )
        return
    }

    val current = resolution
    LaunchedEffect(current, loading) {
        val failure = current as? LinkResolution.Failure ?: return@LaunchedEffect
        if (!loading && !autoFallbackDone) {
            autoFallbackDone = true
            fallbackUrl = failure.sourceUrl
        }
    }
    val resolvedNetwork = when (current) {
        is LinkResolution.Video -> current.network
        is LinkResolution.Post -> current.network
        is LinkResolution.Web -> current.network
        is LinkResolution.Unsupported -> current.network
        else -> network
    }

    if (!loading && current is LinkResolution.Web) {
        // Anonymous by design: the embed page is the public surface, and the
        // post page itself answers with a login wall for a logged-out client.
        CleanPostScreen(
            startUrl = current.url,
            sourceUrl = current.sourceUrl,
            network = current.network,
            onClose = onBack,
            onOpenInBrowser = { n, target -> onOpenInBrowser(n, target) },
            onFallback = { target -> fallbackUrl = target },
            // Never force a single image to fill the screen: image posts and
            // carousels must stay scrollable so the caption and comments show.
            startFullscreen = false,
            fallbackUrl = null,
        )
        return
    }

    BackHandler { onBack() }

    val video = current as? LinkResolution.Video
    val post = current as? LinkResolution.Post
    val mediaOverlay = !loading && video != null
    ImmersiveMode(mediaOverlay)

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(if (mediaOverlay) Modifier else Modifier.navigationBarsPadding()),
        ) {
            if (!mediaOverlay) {
                ViewerTopBar(
                    network = resolvedNetwork,
                    onBack = onBack,
                    onCopy = ::copyLink,
                    onOpenPost = {
                        when (current) {
                            is LinkResolution.Video ->
                                openCleanWeb(current.embedUrl ?: current.sourceUrl, current.sourceUrl)
                            is LinkResolution.Post -> openCleanWeb(
                                targetUrl = current.sourceUrl,
                                sourceUrl = current.sourceUrl,
                                fullscreen = false,
                                fallbackUrl = current.embedUrl,
                            )
                            is LinkResolution.Web ->
                                openCleanWeb(current.url, current.sourceUrl, fullscreen = false)
                            else -> Unit
                        }
                    },
                    onOpenBrowser = if (resolvedNetwork != null) {
                        { onOpenInBrowser(resolvedNetwork, url) }
                    } else null,
                    canOpenPost = current is LinkResolution.Video ||
                        current is LinkResolution.Post ||
                        current is LinkResolution.Web,
                )
            }

            Box(modifier = Modifier.weight(1f)) {
                when {
                    loading -> ViewerLoading(url)
                    current == null -> ViewerError(
                        title = stringResource(R.string.viewer_error_title),
                        body = stringResource(R.string.viewer_error_desc),
                        onRetry = { retryToken++ },
                        onCleanView = { openCleanWeb(url, url, fullscreen = false) },
                        onOpenBrowser = if (network != null) {
                            { onOpenInBrowser(network, url) }
                        } else null,
                        onCopy = ::copyLink,
                    )
                    current is LinkResolution.Video -> VideoContent(
                        video = current,
                        onCleanView = { openCleanWeb(current.embedUrl ?: current.sourceUrl, current.sourceUrl) },
                        onClose = onBack,
                        onFallback = { fallbackUrl = current.sourceUrl },
                    )
                    current is LinkResolution.Post -> PostContent(
                        post = current,
                        onOpenPost = {
                            openCleanWeb(
                                targetUrl = current.sourceUrl,
                                sourceUrl = current.sourceUrl,
                                fullscreen = false,
                                fallbackUrl = current.embedUrl,
                            )
                        },
                        onCopy = ::copyLink,
                        onClose = onBack,
                    )
                    current is LinkResolution.Unsupported -> UnsupportedContent(
                        resolution = current,
                        onOpenBrowser = if (current.network != null) {
                            { onOpenInBrowser(current.network, current.sourceUrl) }
                        } else null,
                        onOpenExternal = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(current.sourceUrl)))
                            }
                        },
                        onCopy = ::copyLink,
                        onClose = onBack,
                    )
                    current is LinkResolution.Failure -> ViewerError(
                        title = stringResource(R.string.viewer_error_title),
                        body = stringResource(R.string.viewer_error_desc),
                        onRetry = { retryToken++ },
                        onCleanView = {
                            openCleanWeb(current.sourceUrl, current.sourceUrl, fullscreen = false)
                        },
                        onOpenBrowser = network?.let { { onOpenInBrowser(it, current.sourceUrl) } },
                        onCopy = ::copyLink,
                    )
                }
            }
        }

        if (mediaOverlay) {
            val overlaySource = video?.sourceUrl ?: post?.sourceUrl
            val overlaySubtitle = video?.title ?: video?.author ?: post?.title ?: post?.author
            if (overlaySource != null) {
                ViewerTopBar(
                    network = resolvedNetwork,
                    onBack = onBack,
                    onCopy = ::copyLink,
                    onOpenPost = {
                        openCleanWeb(video?.embedUrl ?: overlaySource, overlaySource)
                    },
                    onOpenBrowser = if (resolvedNetwork != null) {
                        { onOpenInBrowser(resolvedNetwork, url) }
                    } else null,
                    canOpenPost = true,
                    modifier = Modifier.align(Alignment.TopCenter),
                    translucent = true,
                    subtitle = overlaySubtitle,
                    onShowDetails = if (post != null && post.images.isNotEmpty()) {
                        { showPostDetails = true }
                    } else {
                        null
                    },
                )
            }
        }
    }

    if (showPostDetails && post != null) {
        PostDetailsDialog(
            post = post,
            onDismiss = { showPostDetails = false },
            onOpenPost = {
                openCleanWeb(
                    targetUrl = post.sourceUrl,
                    sourceUrl = post.sourceUrl,
                    fullscreen = false,
                    fallbackUrl = post.embedUrl,
                )
            },
            onCopy = ::copyLink,
        )
    }
}

@Composable
private fun ViewerTopBar(
    network: SocialNetwork?,
    onBack: () -> Unit,
    onCopy: () -> Unit,
    onOpenPost: () -> Unit,
    onOpenBrowser: (() -> Unit)?,
    canOpenPost: Boolean,
    modifier: Modifier = Modifier,
    translucent: Boolean = false,
    subtitle: String? = null,
    onShowDetails: (() -> Unit)? = null,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp),
        tonalElevation = 2.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (translucent) {
                        // In immersive media mode the real status-bar inset is
                        // zero. Keep the controls below the space the status
                        // bar would occupy so they never sit under the
                        // notification header.
                        Modifier.windowInsetsPadding(
                            WindowInsets.statusBarsIgnoringVisibility,
                        )
                    } else {
                        Modifier.statusBarsPadding()
                    }
                )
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
            if (network != null) {
                Spacer(Modifier.width(6.dp))
                NetworkBadge(network, 34)
                Spacer(Modifier.width(9.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = network?.let { networkDisplayName(it) } ?: stringResource(R.string.viewer_title),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle ?: stringResource(R.string.single_post_mode),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box {
                FilledTonalIconButton(
                    onClick = { menuOpen = true },
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ),
                ) {
                    Icon(Icons.Default.MoreVert, contentDescription = null)
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    if (onShowDetails != null) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.post_details)) },
                            onClick = {
                                menuOpen = false
                                onShowDetails()
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.copy_link)) },
                        onClick = {
                            menuOpen = false
                            onCopy()
                        },
                    )
                    if (canOpenPost) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.open_post)) },
                            onClick = {
                                menuOpen = false
                                onOpenPost()
                            },
                        )
                    }
                    if (onOpenBrowser != null) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.open_in_network)) },
                            onClick = {
                                menuOpen = false
                                onOpenBrowser()
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ViewerLoading(url: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator()
            Spacer(Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.viewer_loading),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = url,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 28.dp),
            )
        }
    }
}

@Composable
private fun ViewerError(
    title: String,
    body: String,
    onRetry: () -> Unit,
    onCleanView: () -> Unit,
    onOpenBrowser: (() -> Unit)?,
    onCopy: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(84.dp)
                .clip(RoundedCornerShape(30.dp))
                .background(
                    Brush.linearGradient(
                        listOf(
                            MaterialTheme.colorScheme.error.copy(alpha = 0.24f),
                            MaterialTheme.colorScheme.tertiary.copy(alpha = 0.10f),
                        )
                    )
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "!",
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        Spacer(Modifier.height(18.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(22.dp))
        ExpressiveButton(
            text = stringResource(R.string.retry),
            onClick = onRetry,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        ExpressiveOutlinedButton(
            text = stringResource(R.string.try_clean_view),
            onClick = onCleanView,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        if (onOpenBrowser != null) {
            ExpressiveOutlinedButton(
                text = stringResource(R.string.open_in_network),
                onClick = onOpenBrowser,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
        }
        TextButton(onClick = onCopy, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.copy_link))
        }
    }
}

@Composable
private fun UnsupportedContent(
    resolution: LinkResolution.Unsupported,
    onOpenBrowser: (() -> Unit)?,
    onOpenExternal: () -> Unit,
    onCopy: () -> Unit,
    onClose: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (resolution.network != null) {
            NetworkBadge(resolution.network, 68)
        } else {
            Box(
                modifier = Modifier
                    .size(84.dp)
                    .clip(RoundedCornerShape(30.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(
                                MaterialTheme.colorScheme.secondary.copy(alpha = 0.22f),
                                MaterialTheme.colorScheme.tertiary.copy(alpha = 0.10f),
                            )
                        )
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "↗",
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
        }
        Spacer(Modifier.height(18.dp))
        Text(
            text = stringResource(R.string.link_unsupported),
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.link_unsupported_desc),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(22.dp))
        if (onOpenBrowser != null) {
            ExpressiveButton(
                text = stringResource(R.string.open_in_network),
                onClick = onOpenBrowser,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.open_in_network_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        } else {
            ExpressiveButton(
                text = stringResource(R.string.open_external),
                onClick = onOpenExternal,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = onCopy, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.copy_link))
        }
        TextButton(onClick = onClose, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.close))
        }
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun VideoContent(
    video: LinkResolution.Video,
    onCleanView: () -> Unit,
    onClose: () -> Unit,
    onFallback: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var ended by remember(video.mediaUrl) { mutableStateOf(false) }
    var error by remember(video.mediaUrl) { mutableStateOf<String?>(null) }

    val exoPlayer = remember(video.mediaUrl) {
        val headers = video.headers
        val dataSourceFactory = DefaultHttpDataSource.Factory()
            .setDefaultRequestProperties(headers)
            .setUserAgent(headers["User-Agent"] ?: defaultUserAgent(context))
        val sourceFactory = DefaultMediaSourceFactory(dataSourceFactory)
        ExoPlayer.Builder(context, sourceFactory).build().apply {
            setMediaItem(MediaItem.fromUri(video.mediaUrl))
            prepare()
            playWhenReady = true
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) ended = true
            }

            override fun onPlayerError(playerError: PlaybackException) {
                error = playerError.localizedMessage ?: "Playback error"
                onFallback()
            }
        }
        exoPlayer.addListener(listener)
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> exoPlayer.pause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    LaunchedEffect(exoPlayer) {
        delay(8_000)
        if (!exoPlayer.isPlaying && exoPlayer.currentPosition < 500) {
            onFallback()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = true
                    controllerShowTimeoutMs = 3_000
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    setShutterBackgroundColor(android.graphics.Color.BLACK)
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                }
            },
            update = { view -> view.player = exoPlayer },
            modifier = Modifier.fillMaxSize(),
        )

        if (ended) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.45f)),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = stringResource(R.string.video_ended),
                        color = Color.White,
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    Spacer(Modifier.height(12.dp))
                    ExpressiveButton(
                        text = stringResource(R.string.watch_again),
                        onClick = {
                            ended = false
                            exoPlayer.seekTo(0)
                            exoPlayer.play()
                        },
                    )
                }
            }
        }

        if (error != null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.72f))
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = stringResource(R.string.media_load_error),
                    color = Color.White,
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(16.dp))
                ExpressiveButton(
                    text = stringResource(R.string.use_clean_view),
                    onClick = onCleanView,
                )
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = onClose) {
                    Text(stringResource(R.string.close), color = Color.White)
                }
            }
        }
    }
}

@Composable
private fun PostContent(
    post: LinkResolution.Post,
    onOpenPost: () -> Unit,
    onCopy: () -> Unit,
    onClose: () -> Unit,
) {
    val pagerState = rememberPagerState(
        pageCount = { post.images.size.coerceAtLeast(1) },
    )
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 32.dp),
    ) {
        if (post.images.isNotEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .clip(RoundedCornerShape(28.dp))
                        .aspectRatio(4f / 5f)
                        .background(Color.Black),
                ) {
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize(),
                    ) { page ->
                        AsyncImage(
                            model = post.images[page],
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    if (post.images.size > 1) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 14.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.38f))
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            repeat(post.images.size) { index ->
                                Box(
                                    modifier = Modifier
                                        .size(if (index == pagerState.currentPage) 8.dp else 6.dp)
                                        .background(
                                            color = if (index == pagerState.currentPage) {
                                                Color.White
                                            } else {
                                                Color.White.copy(alpha = 0.4f)
                                            },
                                            shape = CircleShape,
                                        ),
                                )
                            }
                        }
                    }
                }
            }
        }
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (!post.title.isNullOrBlank() || !post.author.isNullOrBlank()) {
                    Column {
                        Text(
                            text = post.title ?: post.author.orEmpty(),
                            style = MaterialTheme.typography.headlineSmall,
                        )
                        if (!post.author.isNullOrBlank() && post.author != post.title) {
                            Text(
                                text = post.author,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                if (!post.text.isNullOrBlank()) {
                    ExpressiveCard {
                        Text(
                            text = post.text,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(18.dp),
                        )
                    }
                }
                if (post.images.size > 1) {
                    Text(
                        text = stringResource(R.string.carousel_hint, post.images.size),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ExpressiveButton(
                    text = stringResource(
                        if (post.images.isNotEmpty()) {
                            R.string.view_comments
                        } else {
                            R.string.open_post
                        }
                    ),
                    onClick = onOpenPost,
                    modifier = Modifier.fillMaxWidth(),
                )
                ExpressiveOutlinedButton(
                    text = stringResource(R.string.copy_link),
                    onClick = onCopy,
                    modifier = Modifier.fillMaxWidth(),
                )
                TextButton(onClick = onClose, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.close))
                }
            }
        }
    }
}

@Composable
private fun PostDetailsDialog(
    post: LinkResolution.Post,
    onDismiss: () -> Unit,
    onOpenPost: () -> Unit,
    onCopy: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.extraLarge,
        title = {
            Text(
                text = post.title ?: post.author ?: stringResource(R.string.post_details),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!post.author.isNullOrBlank() && post.author != post.title) {
                    Text(
                        text = post.author,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (!post.text.isNullOrBlank()) {
                    Text(
                        text = post.text,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onDismiss()
                    onOpenPost()
                },
            ) {
                Text(stringResource(R.string.open_post))
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    onDismiss()
                    onCopy()
                },
            ) {
                Text(stringResource(R.string.copy_link))
            }
        },
    )
}

@Composable
private fun CleanPostScreen(
    startUrl: String,
    sourceUrl: String,
    network: SocialNetwork?,
    onClose: () -> Unit,
    onOpenInBrowser: ((SocialNetwork, String) -> Unit)? = null,
    onFallback: (String) -> Unit = {},
    startFullscreen: Boolean = true,
    fallbackUrl: String? = null,
) {
    val context = LocalContext.current
    val webView = remember {
        android.webkit.WebView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
        }
    }
    var progress by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    var fullscreen by remember(startUrl, startFullscreen) { mutableStateOf(startFullscreen) }
    var fillScreen by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var fallbackTriggered by remember { mutableStateOf(false) }
    var probeScheduled by remember { mutableStateOf(false) }
    var pageHasVideo by remember(startUrl) { mutableStateOf(false) }
    var fallbackLoaded by remember(startUrl) { mutableStateOf(false) }
    var contentWarningShown by remember(startUrl) { mutableStateOf(false) }
    var disposed by remember { mutableStateOf(false) }
    val fullscreenState = rememberUpdatedState(fullscreen)
    val fillScreenState = rememberUpdatedState(fillScreen)

    fun leaveFullscreen() {
        fullscreen = false
        exitFullscreenMedia(webView)
        injectCleanView(webView)
        webView.postDelayed({
            if (!disposed) {
                probePageVideo(webView) { hasVideo -> pageHasVideo = hasVideo }
            }
        }, 800)
    }

    ImmersiveMode(fullscreen)

    BackHandler {
        if (fullscreenState.value) {
            // Back from the media player returns to the post reader first.
            leaveFullscreen()
        } else {
            // The next back leaves the single-post view. For a link received
            // from another app, the viewer then exits to that app.
            onClose()
        }
    }

    DisposableEffect(webView) {
        configureWebView(
            webView = webView,
            tracking = null,
            policy = NoLoginPolicy(SinglePostPolicy(sourceUrl)),
            onPageStarted = {
                progress = 0
                error = null
                probeScheduled = false
            },
            onPageFinished = {
                progress = 100
                if (fullscreenState.value) {
                    injectFullscreenMedia(webView, fillScreenState.value)
                    if (!probeScheduled) {
                        probeScheduled = true
                        webView.postDelayed({
                            if (!disposed && !fallbackTriggered) {
                                probeFullscreenMedia(webView) { playable ->
                                    if (!playable && !disposed && !fallbackTriggered) {
                                        fallbackTriggered = true
                                        onFallback(sourceUrl)
                                    }
                                }
                            }
                        }, 6_500)
                    }
                } else {
                    // Reader mode: keep the page scrollable so the caption,
                    // carousel and comments stay reachable.
                    injectCleanView(webView)
                    webView.postDelayed({
                        if (disposed) return@postDelayed
                        probePageContent(webView) { info ->
                            pageHasVideo = info.hasVideo
                            if (!disposed && !info.hasContent() && !contentWarningShown) {
                                contentWarningShown = true
                                val fallback = fallbackUrl
                                if (fallback != null && !fallbackLoaded &&
                                    webView.url != fallback
                                ) {
                                    fallbackLoaded = true
                                    Toast.makeText(
                                        context,
                                        R.string.comments_need_login,
                                        Toast.LENGTH_LONG,
                                    ).show()
                                    // The embed pages use a desktop-width
                                    // viewport; a little text zoom keeps them
                                    // legible on a phone.
                                    webView.settings.textZoom = 135
                                    webView.loadUrl(fallback)
                                } else {
                                    Toast.makeText(
                                        context,
                                        R.string.comments_need_login,
                                        Toast.LENGTH_LONG,
                                    ).show()
                                }
                            }
                        }
                    }, 3_000)
                }
            },
            onBlocked = {
                Toast.makeText(context, R.string.navigation_blocked, Toast.LENGTH_SHORT).show()
            },
            onError = { message ->
                if (!message.contains("ABORTED", ignoreCase = true)) {
                    error = message
                    if (!fallbackTriggered) {
                        fallbackTriggered = true
                        onFallback(sourceUrl)
                    }
                }
            },
            onProgress = { progress = it },
        )
        onDispose {
            disposed = true
            (webView.parent as? android.view.ViewGroup)?.removeView(webView)
            webView.dismissChromeOverlays()
            webView.stopLoading()
            webView.destroy()
        }
    }

    LaunchedEffect(webView, startUrl) {
        webView.loadAfterLayout(startUrl)
    }

    if (fullscreen) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            AndroidView(
                factory = { webView },
                modifier = Modifier.fillMaxSize(),
            )

            if (progress in 1..99) {
                LinearProgressIndicator(
                    progress = { progress / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .align(Alignment.TopCenter),
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility)
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OverlayCircleButton(
                    icon = Icons.Default.ArrowBack,
                    contentDescription = stringResource(R.string.back),
                    onClick = { leaveFullscreen() },
                )
                Spacer(Modifier.weight(1f))
                Box {
                    OverlayCircleButton(
                        icon = Icons.Default.MoreVert,
                        contentDescription = null,
                        onClick = { menuOpen = true },
                    )
                    DropdownMenu(
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.exit_full_screen)) },
                            onClick = {
                                menuOpen = false
                                leaveFullscreen()
                            },
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    stringResource(
                                        if (fillScreen) R.string.fit_video else R.string.fill_video,
                                    )
                                )
                            },
                            onClick = {
                                menuOpen = false
                                fillScreen = !fillScreen
                                setFullscreenMediaFit(webView, fillScreen)
                            },
                        )
                        if (network != null && onOpenInBrowser != null) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.open_in_network)) },
                                onClick = {
                                    menuOpen = false
                                    onOpenInBrowser(network, sourceUrl)
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.copy_link)) },
                            onClick = {
                                menuOpen = false
                                copyToClipboard(context, sourceUrl)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.close)) },
                            onClick = {
                                menuOpen = false
                                onClose()
                            },
                        )
                    }
                }
            }

            error?.let {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = stringResource(R.string.network_unavailable),
                        color = Color.White,
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = {
                            error = null
                            webView.reload()
                        },
                    ) {
                        Text(stringResource(R.string.retry))
                    }
                }
            }
        }
    } else {
        Column(modifier = Modifier.fillMaxSize()) {
            ScreenTopBar(
                title = network?.let { networkDisplayName(it) }
                    ?: stringResource(R.string.single_post_mode),
                subtitle = if (network != null) {
                    stringResource(R.string.single_post_mode)
                } else {
                    null
                },
                onBack = onClose,
                actions = {
                    if (pageHasVideo) {
                        TextButton(
                            onClick = {
                                fullscreen = true
                                injectFullscreenMedia(webView, fillScreen)
                            },
                        ) {
                            Text(stringResource(R.string.full_screen))
                        }
                    }
                    Box {
                        FilledTonalIconButton(
                            onClick = { menuOpen = true },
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
                            onDismissRequest = { menuOpen = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.open_original_post)) },
                                onClick = {
                                    menuOpen = false
                                    if (webView.url != sourceUrl) webView.loadUrl(sourceUrl)
                                },
                            )
                            if (network != null && onOpenInBrowser != null) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.open_in_network)) },
                                    onClick = {
                                        menuOpen = false
                                        onOpenInBrowser(network, sourceUrl)
                                    },
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.copy_link)) },
                                onClick = {
                                    menuOpen = false
                                    copyToClipboard(context, sourceUrl)
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.close)) },
                                onClick = {
                                    menuOpen = false
                                    onClose()
                                },
                            )
                        }
                    }
                },
            )
            ExpressiveCard(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                border = BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                ),
            ) {
                Text(
                    text = stringResource(R.string.interact_note),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                )
            }
            if (progress in 1..99) {
                LinearProgressIndicator(
                    progress = { progress / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp),
                )
            }
            if (error != null) {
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
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(26.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest),
            ) {
                AndroidView(
                    factory = { webView },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

@Composable
private fun OverlayCircleButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(42.dp)
            .background(Color.Black.copy(alpha = 0.58f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription, tint = Color.White)
    }
}

private fun copyToClipboard(context: Context, text: String) {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    manager.setPrimaryClip(ClipData.newPlainText("link", text))
    Toast.makeText(context, R.string.copied, Toast.LENGTH_SHORT).show()
}
