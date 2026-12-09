package com.noscroller.app.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.noscroller.app.MainViewModel
import com.noscroller.app.R
import com.noscroller.app.UpdateState
import com.noscroller.app.data.SocialNetwork

@Composable
fun NoScrollerRoot(
    vm: MainViewModel,
    onExitApp: () -> Unit = {},
) {
    val context = LocalContext.current
    val dataReady by vm.dataReady.collectAsStateWithLifecycle()
    val locked by vm.locked.collectAsStateWithLifecycle()
    val pendingViewer by vm.pendingViewer.collectAsStateWithLifecycle()
    val pendingLock by vm.pendingLock.collectAsStateWithLifecycle()
    val updateState by vm.updateState.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val navController = rememberNavController()
    var dismissedUpdateVersion by remember { mutableStateOf<String?>(null) }
    var closingViewer by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        vm.messages.collect { message ->
            snackbarHostState.showSnackbar(context.getString(message))
        }
    }

    if (!dataReady) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator()
        }
        return
    }

    if (locked) {
        LockScreen(vm = vm, onUnlocked = {})
        return
    }

    LaunchedEffect(pendingViewer) {
        if (pendingViewer != null) {
            closingViewer = false
            navController.navigate("viewer") { launchSingleTop = true }
            vm.consumePendingViewer()
        }
    }

    LaunchedEffect(pendingLock) {
        val network = pendingLock ?: return@LaunchedEffect
        navController.navigate("locked/${network.key}") { launchSingleTop = true }
        vm.consumePendingLock()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        NavHost(
            navController = navController,
            startDestination = "home",
            modifier = Modifier.fillMaxSize(),
            enterTransition = {
                fadeIn(tween(240)) +
                    slideInHorizontally(
                        animationSpec = tween(340, easing = FastOutSlowInEasing),
                        initialOffsetX = { it / 9 },
                    ) +
                    scaleIn(initialScale = 0.975f, animationSpec = tween(300))
            },
            exitTransition = {
                fadeOut(tween(140)) + scaleOut(targetScale = 0.985f, animationSpec = tween(180))
            },
            popEnterTransition = {
                fadeIn(tween(220)) + scaleIn(initialScale = 0.975f, animationSpec = tween(280))
            },
            popExitTransition = {
                fadeOut(tween(140)) +
                    slideOutHorizontally(
                        animationSpec = tween(240, easing = FastOutSlowInEasing),
                        targetOffsetX = { it / 9 },
                    )
            },
        ) {
            composable("home") {
                HomeScreen(
                    vm = vm,
                    onOpenNetwork = { network -> navController.navigate("hub/${network.key}") },
                    onOpenInbox = { navController.navigate("inbox") },
                    onOpenSettings = { navController.navigate("settings") },
                    onOpenLink = { vm.openViewer(it, source = "pasted") },
                )
            }

            composable(
                route = "hub/{network}",
                arguments = listOf(navArgument("network") { type = NavType.StringType }),
            ) { entry ->
                val network = SocialNetwork.fromKey(entry.arguments?.getString("network"))
                    ?: return@composable
                NetworkHubScreen(
                    network = network,
                    vm = vm,
                    onBack = { navController.popBackStack() },
                    onOpenInbox = { navController.navigate("inbox") },
                )
            }

            composable(
                route = "locked/{network}",
                arguments = listOf(navArgument("network") { type = NavType.StringType }),
            ) { entry ->
                val network = SocialNetwork.fromKey(entry.arguments?.getString("network"))
                    ?: return@composable
                LockedScreen(
                    network = network,
                    limitMinutes = settings.limitFor(network),
                    onBackHome = {
                        navController.popBackStack("home", inclusive = false)
                    },
                    onOpenInbox = { navController.navigate("inbox") },
                )
            }

            composable("viewer") {
                ViewerScreen(
                    vm = vm,
                    onBack = {
                        // ViewerScreen also calls onBack when its URL becomes
                        // null. Guard against popping/destroying twice.
                        if (!closingViewer) {
                            closingViewer = true
                            val external = vm.consumeExternalLaunch()
                            vm.closeViewer()
                            if (external) {
                                // The link came from WhatsApp, a browser or the
                                // share sheet: leave No-Scroller and return
                                // there instead of the home menu.
                                onExitApp()
                            } else {
                                navController.popBackStack()
                            }
                        }
                    },
                    onOpenInBrowser = { network, url -> vm.openInBrowser(network, url) },
                )
            }

            composable("inbox") {
                InboxScreen(
                    vm = vm,
                    onBack = { navController.popBackStack() },
                    onOpenLink = { link -> vm.openSavedLink(link) },
                )
            }

            composable("settings") {
                SettingsScreen(
                    vm = vm,
                    onBack = { navController.popBackStack() },
                    onDataCleared = {
                        navController.popBackStack("home", inclusive = false)
                    },
                )
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding(),
        ) { data ->
            Snackbar(
                snackbarData = data,
                shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
                actionColor = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }
    }

    val readyUpdate = updateState as? UpdateState.Ready
    if (readyUpdate != null && dismissedUpdateVersion != readyUpdate.info.version) {
        AlertDialog(
            onDismissRequest = { dismissedUpdateVersion = readyUpdate.info.version },
            shape = MaterialTheme.shapes.extraLarge,
            title = { Text(stringResource(R.string.update_ready_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.update_ready_body,
                        readyUpdate.info.version,
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = vm::installUpdate) {
                    Text(stringResource(R.string.update_install))
                }
            },
            dismissButton = {
                TextButton(onClick = { dismissedUpdateVersion = readyUpdate.info.version }) {
                    Text(stringResource(R.string.later))
                }
            },
        )
    }
}
