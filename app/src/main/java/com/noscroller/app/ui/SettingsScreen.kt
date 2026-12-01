package com.noscroller.app.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.noscroller.app.BuildConfig
import com.noscroller.app.MainViewModel
import com.noscroller.app.R
import com.noscroller.app.UpdateState
import com.noscroller.app.data.SocialNetwork
import com.noscroller.app.util.LocaleManager

@Composable
fun SettingsScreen(
    vm: MainViewModel,
    onBack: () -> Unit,
    onDataCleared: () -> Unit,
) {
    val context = LocalContext.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    val updateState by vm.updateState.collectAsStateWithLifecycle()
    var pinUnlocked by remember { mutableStateOf(false) }
    var showPinSetup by remember { mutableStateOf(false) }
    var showRemovePin by remember { mutableStateOf(false) }
    var showClearData by remember { mutableStateOf(false) }

    if (settings.hasPin() && !pinUnlocked) {
        PinGate(
            onBack = onBack,
            onUnlock = { pin ->
                if (vm.verifyPin(pin)) {
                    pinUnlocked = true
                    true
                } else {
                    false
                }
            },
        )
        return
    }

    fun openSystemLinkSettings() {
        val packageUri = Uri.parse("package:${context.packageName}")
        val intents = listOf(
            Intent(Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS, packageUri),
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri),
        )
        var opened = false
        for (intent in intents) {
            try {
                context.startActivity(intent)
                opened = true
                break
            } catch (_: Exception) {
            }
        }
        if (!opened) {
            Toast.makeText(context, R.string.no_app_for_settings, Toast.LENGTH_SHORT).show()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding(),
    ) {
        ScreenTopBar(title = stringResource(R.string.settings), onBack = onBack)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = 18.dp,
                end = 18.dp,
                top = 8.dp,
                bottom = 36.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                SectionCard(title = stringResource(R.string.language)) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        LanguageOption(
                            label = stringResource(R.string.language_system),
                            selected = settings.language == "system",
                            onClick = {
                                vm.setLanguage("system")
                                LocaleManager.set(context, "system")
                            },
                        )
                        LanguageOption(
                            label = stringResource(R.string.language_english),
                            selected = settings.language == "en",
                            onClick = {
                                vm.setLanguage("en")
                                LocaleManager.set(context, "en")
                            },
                        )
                        LanguageOption(
                            label = stringResource(R.string.language_spanish),
                            selected = settings.language == "es",
                            onClick = {
                                vm.setLanguage("es")
                                LocaleManager.set(context, "es")
                            },
                        )
                    }
                }
            }

            item {
                SectionCard(
                    title = stringResource(R.string.daily_limits),
                    subtitle = stringResource(R.string.daily_limits_desc),
                ) {
                    SocialNetwork.entries.forEachIndexed { index, network ->
                        LimitRow(
                            network = network,
                            minutes = settings.limitFor(network),
                            onChange = { vm.setLimit(network, it) },
                        )
                        if (index != SocialNetwork.entries.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 10.dp),
                                color = MaterialTheme.colorScheme.outlineVariant,
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    SettingSwitchRow(
                        title = stringResource(R.string.hard_limits),
                        description = stringResource(R.string.hard_limits_desc),
                        checked = settings.hardLimits,
                        onCheckedChange = vm::setHardLimits,
                    )
                }
            }

            item {
                SectionCard(
                    title = stringResource(R.string.idle_timeout),
                    subtitle = stringResource(R.string.idle_timeout_desc),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(10, 20, 30, 60).forEach { seconds ->
                            FilterChip(
                                selected = settings.idleSeconds == seconds,
                                onClick = { vm.setIdleSeconds(seconds) },
                                label = { Text(stringResource(R.string.seconds_value, seconds)) },
                            )
                        }
                    }
                }
            }

            item {
                SectionCard(title = stringResource(R.string.privacy)) {
                    SettingSwitchRow(
                        title = stringResource(R.string.public_resolvers),
                        description = stringResource(R.string.public_resolvers_desc),
                        checked = settings.publicResolvers,
                        onCheckedChange = vm::setPublicResolvers,
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = stringResource(R.string.privacy_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item {
                SectionCard(
                    title = stringResource(R.string.link_handling),
                    subtitle = stringResource(R.string.link_handling_desc),
                ) {
                    Button(
                        onClick = { openSystemLinkSettings() },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.open_settings))
                    }
                }
            }

            item {
                SectionCard(
                    title = stringResource(R.string.updates),
                    subtitle = stringResource(R.string.updates_desc),
                ) {
                    SettingSwitchRow(
                        title = stringResource(R.string.auto_updates),
                        description = stringResource(R.string.auto_updates_desc),
                        checked = settings.autoUpdate,
                        onCheckedChange = vm::setAutoUpdate,
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.version, BuildConfig.VERSION_NAME),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            onClick = { vm.checkForUpdates(manual = true) },
                            enabled = updateState !is UpdateState.Checking &&
                                updateState !is UpdateState.Downloading,
                        ) {
                            Text(stringResource(R.string.check_updates))
                        }
                    }
                    updateStatusText(updateState)?.let { status ->
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = status,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    when (val state = updateState) {
                        is UpdateState.Ready -> {
                            Spacer(Modifier.height(10.dp))
                            Button(
                                onClick = vm::installUpdate,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(stringResource(R.string.update_install))
                            }
                        }
                        is UpdateState.Failed -> {
                            if (state.releaseUrl != null) {
                                Spacer(Modifier.height(4.dp))
                                TextButton(onClick = vm::openUpdateReleasePage) {
                                    Text(stringResource(R.string.open_release_page))
                                }
                            }
                        }
                        else -> Unit
                    }
                }
            }

            item {
                SectionCard(title = stringResource(R.string.notifications)) {
                    InfoLine(stringResource(R.string.notifications_desc))
                    Spacer(Modifier.height(10.dp))
                    InfoLine(stringResource(R.string.background_desc))
                }
            }

            item {
                SectionCard(title = stringResource(R.string.security)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.pin),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                            Text(
                                text = stringResource(R.string.pin_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (settings.hasPin()) {
                            TextButton(onClick = { showPinSetup = true }) {
                                Text(stringResource(R.string.change_pin))
                            }
                        } else {
                            TextButton(onClick = { showPinSetup = true }) {
                                Text(stringResource(R.string.set_pin))
                            }
                        }
                    }
                    if (settings.hasPin()) {
                        Spacer(Modifier.height(8.dp))
                        TextButton(
                            onClick = { showRemovePin = true },
                            modifier = Modifier.align(Alignment.End),
                        ) {
                            Text(stringResource(R.string.remove_pin))
                        }
                        Spacer(Modifier.height(8.dp))
                        SettingSwitchRow(
                            title = stringResource(R.string.app_lock),
                            description = stringResource(R.string.app_lock_desc),
                            checked = settings.appLock,
                            onCheckedChange = vm::setAppLock,
                        )
                    }
                }
            }

            item {
                SectionCard(
                    title = stringResource(R.string.clear_data),
                    subtitle = stringResource(R.string.clear_data_desc),
                ) {
                    OutlinedButton(
                        onClick = { showClearData = true },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.clear_data))
                    }
                }
            }

            item {
                SectionCard(title = stringResource(R.string.about)) {
                    Text(
                        text = stringResource(R.string.version, BuildConfig.VERSION_NAME),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.built_for),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    if (showPinSetup) {
        PinSetupDialog(
            onDismiss = { showPinSetup = false },
            onConfirm = { pin ->
                vm.setPin(pin)
                pinUnlocked = true
                showPinSetup = false
            },
        )
    }

    if (showRemovePin) {
        AlertDialog(
            onDismissRequest = { showRemovePin = false },
            title = { Text(stringResource(R.string.remove_pin)) },
            text = { Text(stringResource(R.string.pin_desc)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showRemovePin = false
                        vm.removePin()
                    },
                ) {
                    Text(stringResource(R.string.remove_pin))
                }
            },
            dismissButton = {
                TextButton(onClick = { showRemovePin = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    if (showClearData) {
        AlertDialog(
            onDismissRequest = { showClearData = false },
            title = { Text(stringResource(R.string.clear_data)) },
            text = { Text(stringResource(R.string.clear_data_confirm)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearData = false
                        vm.clearAllData()
                        onDataCleared()
                    },
                ) {
                    Text(stringResource(R.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearData = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

@Composable
private fun updateStatusText(state: UpdateState): String? = when (state) {
    UpdateState.Idle -> null
    UpdateState.Checking -> stringResource(R.string.update_checking)
    UpdateState.UpToDate -> stringResource(R.string.update_up_to_date)
    is UpdateState.Available -> stringResource(R.string.update_available)
    is UpdateState.Downloading ->
        stringResource(R.string.update_downloading, state.progress)
    is UpdateState.Ready ->
        stringResource(R.string.update_ready_status, state.info.version)
    is UpdateState.Failed -> stringResource(state.message)
}

@Composable
private fun LanguageOption(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilterChip(
            selected = selected,
            onClick = onClick,
            label = { Text(label) },
        )
    }
}

@Composable
private fun LimitRow(
    network: SocialNetwork,
    minutes: Int,
    onChange: (Int) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NetworkBadge(network, 34)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = networkDisplayName(network),
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                text = stringResource(R.string.per_network, minutes),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(
            onClick = { onChange((minutes - 5).coerceAtLeast(5)) },
            enabled = minutes > 5,
        ) {
            Text("−", style = MaterialTheme.typography.titleLarge)
        }
        Text(
            text = minutes.toString(),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(34.dp),
        )
        IconButton(
            onClick = { onChange((minutes + 5).coerceAtMost(120)) },
            enabled = minutes < 120,
        ) {
            Text("+", style = MaterialTheme.typography.titleLarge)
        }
    }
}

@Composable
private fun InfoLine(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun PinGate(
    onBack: () -> Unit,
    onUnlock: (String) -> Boolean,
) {
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        ScreenTopBar(title = stringResource(R.string.settings), onBack = onBack)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(28.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.enter_pin),
                style = MaterialTheme.typography.headlineSmall,
            )
            Spacer(Modifier.height(18.dp))
            OutlinedTextField(
                value = pin,
                onValueChange = {
                    if (it.length <= 4 && it.all(Char::isDigit)) {
                        pin = it
                        error = false
                    }
                },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                isError = error,
                modifier = Modifier.fillMaxWidth(),
            )
            if (error) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.wrong_pin),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Spacer(Modifier.height(14.dp))
            Button(
                onClick = {
                    if (pin.length == 4 && onUnlock(pin)) {
                        error = false
                    } else {
                        error = true
                    }
                },
                enabled = pin.length == 4,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.unlock))
            }
        }
    }
}

@Composable
private fun PinSetupDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var pin by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val pinLengthError = stringResource(R.string.pin_length)
    val pinMismatchError = stringResource(R.string.pin_mismatch)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.set_pin)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = pin,
                    onValueChange = {
                        if (it.length <= 4 && it.all(Char::isDigit)) pin = it
                        error = null
                    },
                    label = { Text(stringResource(R.string.enter_pin)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    isError = error != null,
                )
                OutlinedTextField(
                    value = confirmation,
                    onValueChange = {
                        if (it.length <= 4 && it.all(Char::isDigit)) confirmation = it
                        error = null
                    },
                    label = { Text(stringResource(R.string.confirm)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    isError = error != null,
                )
                error?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    error = when {
                        pin.length != 4 -> pinLengthError
                        pin != confirmation -> pinMismatchError
                        else -> null
                    }
                    if (error == null) onConfirm(pin)
                },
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
