package com.noscroller.app.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.noscroller.app.MainViewModel
import com.noscroller.app.R
import com.noscroller.app.data.SocialNetwork

/**
 * Everything No-Scroller offers for one network: the remaining budget, the
 * browser tab for anything behind a login, and the single-post viewer for
 * public links. There is no account here and no way to create one.
 */
@Composable
fun NetworkHubScreen(
    network: SocialNetwork,
    vm: MainViewModel,
    onBack: () -> Unit,
    onOpenInbox: () -> Unit,
) {
    val context = LocalContext.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    val usage by vm.usage.collectAsStateWithLifecycle()
    val links by vm.links.collectAsStateWithLifecycle()
    var pasted by remember { mutableStateOf("") }

    val today = java.time.LocalDate.now().toString()
    val budgetMillis = settings.limitFor(network) * 60_000L
    val used = if (usage.date == today) usage.usedMillis(network) else 0L
    val remaining = (budgetMillis - used).coerceAtLeast(0L)
    val blocked = settings.hardLimits && used >= budgetMillis
    val networkLinks = links.filter { it.network == network }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { }

    fun openBrowserTab(url: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        vm.openInBrowser(network, url)
    }

    ExpressiveBackground {
        Column(modifier = Modifier.fillMaxSize()) {
            ScreenTopBar(
                title = networkDisplayName(network),
                subtitle = stringResource(R.string.hub_subtitle),
                onBack = onBack,
            )
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(
                    start = 20.dp,
                    end = 20.dp,
                    top = 14.dp,
                    bottom = 40.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                item {
                    ExpressiveCard(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ) {
                        Column(Modifier.padding(24.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                NetworkBadge(network, 44)
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    text = stringResource(R.string.today),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(
                                        alpha = 0.75f,
                                    ),
                                )
                            }
                            Spacer(Modifier.height(14.dp))
                            AnimatedClockText(
                                text = formatClock(remaining),
                                color = if (remaining <= 0L) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                },
                                fontSize = 44.sp,
                            )
                            Text(
                                text = stringResource(
                                    R.string.hub_budget_line,
                                    formatMinutes(remaining),
                                    settings.limitFor(network),
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(
                                    alpha = 0.78f,
                                ),
                            )
                            Spacer(Modifier.height(16.dp))
                            ExpressiveProgressBar(
                                progress = if (budgetMillis > 0L) {
                                    (used.toFloat() / budgetMillis.toFloat()).coerceIn(0f, 1f)
                                } else {
                                    0f
                                },
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(
                                    alpha = 0.12f,
                                ),
                            )
                        }
                    }
                }

                if (blocked) {
                    item {
                        SectionCard(
                            title = stringResource(R.string.limit_reached),
                            subtitle = stringResource(
                                R.string.locked_body,
                                settings.limitFor(network),
                            ),
                        ) {
                            Text(
                                text = stringResource(R.string.locked_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(14.dp))
                            ExpressiveOutlinedButton(
                                text = stringResource(R.string.saved_links),
                                onClick = onOpenInbox,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                } else {
                    item {
                        SectionCard(
                            title = stringResource(R.string.hub_browser_title),
                            subtitle = stringResource(R.string.hub_browser_desc),
                        ) {
                            ExpressiveButton(
                                text = stringResource(R.string.hub_open_browser),
                                onClick = { openBrowserTab(network.homeUrl) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = stringResource(R.string.hub_browser_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                item {
                    SectionCard(
                        title = stringResource(R.string.hub_viewer_title),
                        subtitle = stringResource(R.string.hub_viewer_desc),
                    ) {
                        OutlinedTextField(
                            value = pasted,
                            onValueChange = { pasted = it },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text(stringResource(R.string.paste_link_hint)) },
                            singleLine = true,
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        )
                        Spacer(Modifier.height(12.dp))
                        ExpressiveButton(
                            text = stringResource(R.string.open_link),
                            onClick = {
                                vm.openViewer(pasted, source = "pasted")
                                pasted = ""
                            },
                            enabled = pasted.isNotBlank() && !blocked,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                if (networkLinks.isNotEmpty()) {
                    item {
                        ExpressiveSectionTitle(
                            title = stringResource(R.string.saved_links),
                            trailing = {
                                AccentPill(text = networkLinks.size.toString())
                            },
                        )
                    }
                    items(networkLinks, key = { it.id }) { link ->
                        ExpressiveCard(onClick = { vm.openSavedLink(link) }) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = link.title ?: link.url,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = link.url,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                FilledTonalIconButton(
                                    onClick = { vm.deleteLink(link) },
                                    shape = CircleShape,
                                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    ),
                                ) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = stringResource(R.string.delete_link),
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    SectionCard(
                        title = stringResource(R.string.anon_title),
                        subtitle = stringResource(R.string.anon_desc),
                    ) {
                        Text(
                            text = stringResource(R.string.anon_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (settings.blockOverlayEnabled && !Settings.canDrawOverlays(context)) {
                            Spacer(Modifier.height(12.dp))
                            ExpressiveOutlinedButton(
                                text = stringResource(R.string.grant_overlay),
                                onClick = {
                                    val intent = Intent(
                                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                        Uri.parse("package:${context.packageName}"),
                                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    runCatching { context.startActivity(intent) }
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        TextButton(
                            onClick = onOpenInbox,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(stringResource(R.string.open_inbox))
                        }
                    }
                }
            }
        }
    }
}
