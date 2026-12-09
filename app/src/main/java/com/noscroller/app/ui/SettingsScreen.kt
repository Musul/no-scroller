package com.noscroller.app.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.noscroller.app.BuildConfig
import com.noscroller.app.MainViewModel
import com.noscroller.app.R
import com.noscroller.app.UpdateState
import com.noscroller.app.data.SocialNetwork
import com.noscroller.app.ui.theme.ThemeMode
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

    ExpressiveBackground {
        Column(modifier = Modifier.fillMaxSize()) {
            ScreenTopBar(
                title = stringResource(R.string.settings),
                subtitle = stringResource(R.string.settings_subtitle),
                onBack = onBack,
            )
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    start = 18.dp,
                    end = 18.dp,
                    top = 14.dp,
                    bottom = 40.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                item {
                    AppearanceSection(
                        selected = settings.themeMode,
                        onSelect = vm::setThemeMode,
                    )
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
                                Spacer(Modifier.height(12.dp))
                                ThinDivider()
                                Spacer(Modifier.height(12.dp))
                            }
                        }
                        Spacer(Modifier.height(18.dp))
                        SettingSwitchRow(
                            title = stringResource(R.string.hard_limits),
                            description = stringResource(R.string.hard_limits_desc),
                            checked = settings.hardLimits,
                            onCheckedChange = vm::setHardLimits,
                        )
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
                        title = stringResource(R.string.anon_title),
                        subtitle = stringResource(R.string.anon_desc),
                    ) {
                        InfoLine(stringResource(R.string.anon_note))
                    }
                }

                item {
                    SectionCard(
                        title = stringResource(R.string.link_handling),
                        subtitle = stringResource(R.string.link_handling_desc),
                    ) {
                        ExpressiveButton(
                            text = stringResource(R.string.open_settings),
                            onClick = { openSystemLinkSettings() },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                item {
                    UpdatesSection(
                        updateState = updateState,
                        autoUpdate = settings.autoUpdate,
                        onAutoUpdate = vm::setAutoUpdate,
                        onCheck = { vm.checkForUpdates(manual = true) },
                        onInstall = vm::installUpdate,
                        onOpenRelease = vm::openUpdateReleasePage,
                    )
                }

                item {
                    SectionCard(
                        title = stringResource(R.string.notifications),
                        subtitle = stringResource(R.string.notifications_desc),
                    ) {
                        SettingSwitchRow(
                            title = stringResource(R.string.notif_timer_title_row),
                            description = stringResource(R.string.notif_timer_desc_row),
                            checked = settings.notificationsEnabled,
                            onCheckedChange = vm::setNotificationsEnabled,
                        )
                        Spacer(Modifier.height(14.dp))
                        SettingSwitchRow(
                            title = stringResource(R.string.overlay_title_row),
                            description = stringResource(R.string.overlay_desc_row),
                            checked = settings.blockOverlayEnabled,
                            onCheckedChange = vm::setBlockOverlayEnabled,
                        )
                        if (settings.blockOverlayEnabled && !Settings.canDrawOverlays(context)) {
                            Spacer(Modifier.height(10.dp))
                            ExpressiveOutlinedButton(
                                text = stringResource(R.string.grant_overlay),
                                onClick = {
                                    val intent = Intent(
                                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                        Uri.parse("package:${context.packageName}"),
                                    )
                                    runCatching { context.startActivity(intent) }
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        Spacer(Modifier.height(14.dp))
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
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = stringResource(R.string.pin_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            TextButton(onClick = { showPinSetup = true }) {
                                Text(
                                    stringResource(
                                        if (settings.hasPin()) {
                                            R.string.change_pin
                                        } else {
                                            R.string.set_pin
                                        }
                                    )
                                )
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
                        ExpressiveOutlinedButton(
                            text = stringResource(R.string.clear_data),
                            onClick = { showClearData = true },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                item {
                    AboutSection()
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
            shape = MaterialTheme.shapes.extraLarge,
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
            shape = MaterialTheme.shapes.extraLarge,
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
private fun AppearanceSection(
    selected: String,
    onSelect: (String) -> Unit,
) {
    SectionCard(
        title = stringResource(R.string.appearance),
        subtitle = stringResource(R.string.appearance_desc),
    ) {
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(ThemeMode.entries) { mode ->
                ThemeOptionCard(
                    mode = mode,
                    selected = selected == mode.key,
                    onClick = { onSelect(mode.key) },
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.theme_amoled_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ThemeOptionCard(
    mode: ThemeMode,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val previewBackground = when (mode) {
        ThemeMode.AMOLED -> Color.Black
        ThemeMode.DARK -> Color(0xFF0B0F10)
        ThemeMode.LIGHT -> Color(0xFFF4FAF7)
        ThemeMode.SYSTEM -> null
    }
    val previewSurface = when (mode) {
        ThemeMode.AMOLED -> Color(0xFF050807)
        ThemeMode.DARK -> Color(0xFF151A1D)
        ThemeMode.LIGHT -> Color.White
        ThemeMode.SYSTEM -> null
    }
    val label = stringResource(
        when (mode) {
            ThemeMode.AMOLED -> R.string.theme_amoled
            ThemeMode.DARK -> R.string.theme_dark
            ThemeMode.LIGHT -> R.string.theme_light
            ThemeMode.SYSTEM -> R.string.theme_system
        }
    )
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier = Modifier
            .width(104.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.outlineVariant
                },
                shape = shape,
            )
            .clickable(onClick = onClick)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp)
                .clip(RoundedCornerShape(15.dp))
                .background(
                    if (mode == ThemeMode.SYSTEM) {
                        Brush.linearGradient(
                            listOf(Color(0xFF0B0F10), Color(0xFFF4FAF7)),
                        )
                    } else {
                        Brush.linearGradient(
                            listOf(previewBackground ?: Color.Black, previewSurface ?: Color.Black),
                        )
                    }
                )
                .border(
                    1.dp,
                    if (selected) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    },
                    RoundedCornerShape(15.dp),
                ),
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(7.dp)
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
            )
        }
        Spacer(Modifier.height(7.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            maxLines = 1,
        )
        if (selected) {
            Text(
                text = "✓",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        } else {
            Spacer(Modifier.height(15.dp))
        }
    }
}

@Composable
private fun UpdatesSection(
    updateState: UpdateState,
    autoUpdate: Boolean,
    onAutoUpdate: (Boolean) -> Unit,
    onCheck: () -> Unit,
    onInstall: () -> Unit,
    onOpenRelease: () -> Unit,
) {
    SectionCard(
        title = stringResource(R.string.updates),
        subtitle = stringResource(R.string.updates_desc),
    ) {
        SettingSwitchRow(
            title = stringResource(R.string.auto_updates),
            description = stringResource(R.string.auto_updates_desc),
            checked = autoUpdate,
            onCheckedChange = onAutoUpdate,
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
                onClick = onCheck,
                enabled = updateState !is UpdateState.Checking &&
                    updateState !is UpdateState.Downloading,
            ) {
                Text(stringResource(R.string.check_updates))
            }
        }
        val status = updateStatusText(updateState)
        AnimatedVisibility(
            visible = status != null,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            Text(
                text = status.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        when (val state = updateState) {
            is UpdateState.Ready -> {
                Spacer(Modifier.height(10.dp))
                ExpressiveButton(
                    text = stringResource(R.string.update_install),
                    onClick = onInstall,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            is UpdateState.Failed -> {
                if (state.releaseUrl != null) {
                    Spacer(Modifier.height(4.dp))
                    TextButton(onClick = onOpenRelease) {
                        Text(stringResource(R.string.open_release_page))
                    }
                }
            }
            else -> Unit
        }
    }
}

@Composable
private fun AboutSection() {
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.24f),
                                MaterialTheme.colorScheme.secondary.copy(alpha = 0.12f),
                            )
                        )
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "◐",
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = stringResource(R.string.version, BuildConfig.VERSION_NAME),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = stringResource(R.string.built_for),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
private fun LimitRow(
    network: SocialNetwork,
    minutes: Int,
    onChange: (Int) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NetworkBadge(network, 40)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = networkDisplayName(network),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = stringResource(R.string.per_network, minutes),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .padding(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilledTonalIconButton(
                onClick = { onChange((minutes - 5).coerceAtLeast(5)) },
                enabled = minutes > 5,
                shape = CircleShape,
                modifier = Modifier.size(34.dp),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = Color.Transparent,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
            ) {
                Text("−", style = MaterialTheme.typography.titleLarge)
            }
            AnimatedContent(
                targetState = minutes,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "limit",
            ) { value ->
                Text(
                    text = value.toString(),
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.width(34.dp),
                )
            }
            FilledTonalIconButton(
                onClick = { onChange((minutes + 5).coerceAtMost(120)) },
                enabled = minutes < 120,
                shape = CircleShape,
                modifier = Modifier.size(34.dp),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = Color.Transparent,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
            ) {
                Text("+", style = MaterialTheme.typography.titleLarge)
            }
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

    ExpressiveBackground {
        Column(modifier = Modifier.fillMaxSize()) {
            ScreenTopBar(title = stringResource(R.string.settings), onBack = onBack)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(28.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                SectionCard {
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
                        shape = RoundedCornerShape(18.dp),
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.NumberPassword,
                        ),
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
                    ExpressiveButton(
                        text = stringResource(R.string.unlock),
                        onClick = {
                            if (pin.length == 4 && onUnlock(pin)) {
                                error = false
                            } else {
                                error = true
                            }
                        },
                        enabled = pin.length == 4,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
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
        shape = MaterialTheme.shapes.extraLarge,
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
                    shape = RoundedCornerShape(18.dp),
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.NumberPassword,
                    ),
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
                    shape = RoundedCornerShape(18.dp),
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.NumberPassword,
                    ),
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
