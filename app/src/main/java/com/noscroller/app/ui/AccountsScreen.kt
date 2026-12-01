package com.noscroller.app.ui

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.noscroller.app.MainViewModel
import com.noscroller.app.R
import com.noscroller.app.data.Account
import com.noscroller.app.data.SavedCredentials
import com.noscroller.app.data.SocialNetwork
import com.noscroller.app.web.SessionManager
import kotlinx.coroutines.launch

@Composable
fun AccountsScreen(
    network: SocialNetwork,
    vm: MainViewModel,
    onBack: () -> Unit,
    onLogin: (Account) -> Unit,
    onOpen: (Account) -> Unit,
) {
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    val networkAccounts = accounts.filter { it.network == network }
    val scope = rememberCoroutineScope()
    var showAdd by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<Account?>(null) }
    var credentialsTarget by remember { mutableStateOf<Account?>(null) }

    ExpressiveBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
        ) {
            ScreenTopBar(
                title = networkDisplayName(network),
                subtitle = stringResource(R.string.accounts),
                onBack = onBack,
                actions = {
                    FilledTonalIconButton(
                        onClick = { showAdd = true },
                        shape = androidx.compose.foundation.shape.CircleShape,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                    ) {
                        Icon(
                            Icons.Default.Add,
                            contentDescription = stringResource(R.string.add_account),
                        )
                    }
                },
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    start = 18.dp,
                    end = 18.dp,
                    top = 14.dp,
                    bottom = 40.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (!SessionManager.profilesSupported()) {
                    item {
                        ExpressiveCard(
                            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.38f),
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                            border = BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.error.copy(alpha = 0.3f),
                            ),
                        ) {
                            Text(
                                text = stringResource(R.string.session_isolation_warning),
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    }
                }

                if (networkAccounts.isEmpty()) {
                    item {
                        EmptyState(
                            title = stringResource(R.string.no_accounts),
                            body = stringResource(R.string.no_accounts_desc),
                        )
                    }
                    item {
                        ExpressiveButton(
                            text = stringResource(R.string.add_first_account),
                            onClick = { showAdd = true },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                itemsIndexed(networkAccounts, key = { _, account -> account.id }) { index, account ->
                    StaggeredAppear(
                        index = index,
                        modifier = Modifier.animateItem(),
                    ) {
                        AccountCard(
                            account = account,
                            onOpen = { onOpen(account) },
                            onLogin = { onLogin(account) },
                            onSetDefault = { vm.setDefaultAccount(account) },
                            onEditCredentials = { credentialsTarget = account },
                            onClearSession = {
                                scope.launch { vm.clearSession(account) }
                            },
                            onDelete = { deleteTarget = account },
                        )
                    }
                }

                if (networkAccounts.isNotEmpty()) {
                    item {
                        Spacer(Modifier.height(4.dp))
                        ExpressiveButton(
                            text = stringResource(R.string.add_account),
                            onClick = { showAdd = true },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }
    }

    if (showAdd) {
        AddAccountDialog(
            network = network,
            suggestedLabel = if (networkAccounts.isEmpty()) "Personal" else "",
            onDismiss = { showAdd = false },
            onConfirm = { label, username, password, savePassword ->
                scope.launch {
                    val account = vm.addAccount(
                        network = network,
                        label = label,
                        username = username,
                        password = password,
                        saveCredentials = savePassword,
                    )
                    if (account != null) {
                        showAdd = false
                        onLogin(account)
                    }
                }
            },
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text(stringResource(R.string.delete_account)) },
            text = { Text(stringResource(R.string.delete_account_confirm, target.label)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleteTarget = null
                        scope.launch {
                            vm.deleteAccount(target)
                            vm.emitMessage(R.string.account_deleted)
                        }
                    },
                ) {
                    Text(stringResource(R.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    credentialsTarget?.let { target ->
        EditCredentialsDialog(
            account = target,
            initial = vm.getCredentials(target.id),
            onDismiss = { credentialsTarget = null },
            onConfirm = { username, password ->
                val saved = vm.saveCredentials(target.id, username, password)
                credentialsTarget = null
                vm.emitMessage(
                    if (saved) R.string.credentials_saved else R.string.credentials_not_saved,
                )
            },
        )
    }
}

@Composable
private fun EditCredentialsDialog(
    account: Account,
    initial: SavedCredentials?,
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit,
) {
    var username by remember(account.id) { mutableStateOf(initial?.username.orEmpty()) }
    var password by remember(account.id) { mutableStateOf(initial?.password.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.update_saved_login) + " · " + account.label) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text(stringResource(R.string.username_optional)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(stringResource(R.string.password_optional)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = stringResource(R.string.save_password_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(username, password) },
                enabled = username.isNotBlank() || password.isNotBlank(),
            ) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}

@Composable
private fun AccountCard(
    account: Account,
    onOpen: () -> Unit,
    onLogin: () -> Unit,
    onSetDefault: () -> Unit,
    onEditCredentials: () -> Unit,
    onClearSession: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }

    ExpressiveCard(
        onClick = if (account.loggedIn) onOpen else null,
    ) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                NetworkBadge(account.network, 46)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = account.label,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (account.isDefault) {
                            Spacer(Modifier.width(8.dp))
                            AccentPill(text = stringResource(R.string.default_account))
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .background(
                                    if (account.loggedIn) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    androidx.compose.foundation.shape.CircleShape,
                                ),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (account.loggedIn) {
                                stringResource(R.string.logged_in)
                            } else {
                                stringResource(R.string.not_logged_in)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (account.loggedIn) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                }
                Box {
                    FilledTonalIconButton(
                        onClick = { menuOpen = true },
                        shape = androidx.compose.foundation.shape.CircleShape,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                    ) {
                        Icon(Icons.Default.MoreVert, contentDescription = null)
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        if (!account.isDefault) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.set_default)) },
                                onClick = {
                                    menuOpen = false
                                    onSetDefault()
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.update_saved_login)) },
                            onClick = {
                                menuOpen = false
                                onEditCredentials()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.clear_session)) },
                            onClick = {
                                menuOpen = false
                                onClearSession()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.delete)) },
                            onClick = {
                                menuOpen = false
                                onDelete()
                            },
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ExpressiveButton(
                    text = stringResource(R.string.open),
                    onClick = onOpen,
                    enabled = account.loggedIn,
                    modifier = Modifier.weight(1f),
                )
                ExpressiveOutlinedButton(
                    text = stringResource(
                        if (account.loggedIn) R.string.re_login else R.string.login,
                    ),
                    onClick = onLogin,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun AddAccountDialog(
    network: SocialNetwork,
    suggestedLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String, String, String, Boolean) -> Unit,
) {
    var label by remember { mutableStateOf(suggestedLabel) }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var savePassword by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.add_account) + " · " + networkDisplayName(network)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text(stringResource(R.string.account_label)) },
                    placeholder = { Text(stringResource(R.string.account_label_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text(stringResource(R.string.username_optional)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(stringResource(R.string.password_optional)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = savePassword, onCheckedChange = { savePassword = it })
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.save_password),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            text = stringResource(R.string.save_password_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.credentials_warning),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(label, username, password, savePassword) },
                enabled = label.isNotBlank(),
            ) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        },
    )
}
