package com.noscroller.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import com.noscroller.app.data.SocialNetwork

@Composable
fun NoScrollerRoot(vm: MainViewModel) {
    val context = LocalContext.current
    val dataReady by vm.dataReady.collectAsStateWithLifecycle()
    val locked by vm.locked.collectAsStateWithLifecycle()
    val pendingViewer by vm.pendingViewer.collectAsStateWithLifecycle()
    val pendingBrowser by vm.pendingBrowser.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val navController = rememberNavController()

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
                        vm.closeViewer()
                        navController.popBackStack()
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
}
