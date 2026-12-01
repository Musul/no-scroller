package com.noscroller.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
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
    val pendingBrowser by vm.pendingBrowser.collectAsStateWithLifecycle()
    val updateState by vm.updateState.collectAsStateWithLifecycle()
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
            navController.navigate("viewer") {
                launchSingleTop = true
            }
            vm.consumePendingViewer()
        }
    }

    LaunchedEffect(pendingBrowser) {
        val launch = pendingBrowser ?: return@LaunchedEffect
        if (launch.accountId != null) {
            navController.navigate("browser/${launch.network.key}/${launch.accountId}") {
                launchSingleTop = true
            }
        } else {
            navController.navigate("accounts/${launch.network.key}") {
                launchSingleTop = true
            }
        }
        vm.consumePendingBrowser()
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
        ) {
            composable("home") {
                HomeScreen(
                    vm = vm,
                    onOpenNetwork = { network ->
                        val account = vm.accountFor(network)
                        when {
                            account == null -> navController.navigate("accounts/${network.key}")
                            !account.loggedIn -> navController.navigate("login/${account.id}")
                            else -> vm.launchBrowser(network)
                        }
                    },
                    onManageAccounts = { network ->
                        navController.navigate("accounts/${network.key}")
                    },
                    onOpenInbox = { navController.navigate("inbox") },
                    onOpenSettings = { navController.navigate("settings") },
                    onOpenLink = { vm.openViewer(it, source = "pasted") },
                )
            }

            composable(
                route = "accounts/{network}",
                arguments = listOf(navArgument("network") { type = NavType.StringType }),
            ) { entry ->
                val network = SocialNetwork.fromKey(entry.arguments?.getString("network")) ?: return@composable
                AccountsScreen(
                    network = network,
                    vm = vm,
                    onBack = { navController.popBackStack() },
                    onLogin = { account -> navController.navigate("login/${account.id}") },
                    onOpen = { account ->
                        navController.navigate("browser/${network.key}/${account.id}")
                    },
                )
            }

            composable(
                route = "login/{accountId}",
                arguments = listOf(navArgument("accountId") { type = NavType.StringType }),
            ) { entry ->
                val accountId = entry.arguments?.getString("accountId") ?: return@composable
                val account = vm.accountById(accountId)
                if (account == null) {
                    LaunchedEffect(Unit) { navController.popBackStack() }
                } else {
                    LoginScreen(
                        account = account,
                        vm = vm,
                        onBack = { navController.popBackStack() },
                        onSaved = { navController.popBackStack() },
                    )
                }
            }

            composable(
                route = "browser/{network}/{accountId}",
                arguments = listOf(
                    navArgument("network") { type = NavType.StringType },
                    navArgument("accountId") { type = NavType.StringType },
                ),
            ) { entry ->
                val network = SocialNetwork.fromKey(entry.arguments?.getString("network")) ?: return@composable
                val accountId = entry.arguments?.getString("accountId") ?: return@composable
                BrowserScreen(
                    network = network,
                    accountId = accountId,
                    vm = vm,
                    onBack = { navController.popBackStack() },
                    onSwitchAccount = { account ->
                        navController.navigate("browser/${network.key}/${account.id}") {
                            popUpTo(entry.destination.id) { inclusive = true }
                        }
                    },
                    onManageAccounts = { navController.navigate("accounts/${network.key}") },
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
                                // The link came from WhatsApp, a browser or
                                // the share sheet: leave No-Scroller and
                                // return there instead of the home menu.
                                onExitApp()
                            } else {
                                navController.popBackStack()
                            }
                        }
                    },
                    onOpenBrowser = { network, url ->
                        vm.launchBrowser(network, url)
                    },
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
        )
    }

    val readyUpdate = updateState as? UpdateState.Ready
    if (readyUpdate != null && dismissedUpdateVersion != readyUpdate.info.version) {
        AlertDialog(
            onDismissRequest = { dismissedUpdateVersion = readyUpdate.info.version },
            title = { Text(stringResource(R.string.update_ready_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.update_ready_body,
                        readyUpdate.info.version,
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = vm::installUpdate,
                ) {
                    Text(stringResource(R.string.update_install))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { dismissedUpdateVersion = readyUpdate.info.version },
                ) {
                    Text(stringResource(R.string.later))
                }
            },
        )
    }
}
