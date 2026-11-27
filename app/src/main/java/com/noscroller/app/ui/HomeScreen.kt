package com.noscroller.app.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.noscroller.app.MainViewModel
import com.noscroller.app.R
import com.noscroller.app.data.SocialNetwork
import java.time.LocalDate

@Composable
fun HomeScreen(
    vm: MainViewModel,
    onOpenNetwork: (SocialNetwork) -> Unit,
    onManageAccounts: (SocialNetwork) -> Unit,
    onOpenInbox: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenLink: (String) -> Unit,
) {
    val context = LocalContext.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    val usage by vm.usage.collectAsStateWithLifecycle()
    val links by vm.links.collectAsStateWithLifecycle()
    val today = LocalDate.now().toString()
    var pasted by remember { mutableStateOf("") }

    val totalBudget = SocialNetwork.entries.sumOf { settings.limitFor(it) * 60_000L }
    val totalUsed = SocialNetwork.entries.sumOf { network ->
        if (usage.date == today) usage.usedMillis(network) else 0L
    }
    val totalRemaining = (totalBudget - totalUsed).coerceAtLeast(0L)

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

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = 18.dp,
            end = 18.dp,
            top = 10.dp,
            bottom = 36.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.home_title),
                        style = MaterialTheme.typography.displaySmall,
                    )
                    Text(
                        text = stringResource(R.string.home_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = stringResource(R.string.settings),
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(26.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.62f),
                ),
            ) {
                Column(Modifier.padding(20.dp)) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.today),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = formatClock(totalRemaining),
                                style = MaterialTheme.typography.displaySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                            Text(
                                text = stringResource(R.string.time_left_today, formatMinutes(totalRemaining)),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                        ) {
                            Text(
                                text = stringResource(R.string.used_today, formatMinutes(totalUsed)),
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    val fraction = if (totalBudget > 0) {
                        (totalUsed.toFloat() / totalBudget.toFloat()).coerceIn(0f, 1f)
                    } else 0f
                    LinearProgressIndicator(
                        progress = { fraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp),
                        color = if (totalRemaining <= 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.12f),
                    )
                }
            }
        }

        item {
            Text(
                text = stringResource(R.string.today_usage),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 4.dp),
            )
        }

        items(SocialNetwork.entries) { network ->
            val networkAccounts = accounts.filter { it.network == network }
            val defaultAccount = networkAccounts.firstOrNull { it.isDefault } ?: networkAccounts.firstOrNull()
            val limitMillis = settings.limitFor(network) * 60_000L
            val used = if (usage.date == today) usage.usedMillis(network) else 0L
            val remaining = (limitMillis - used).coerceAtLeast(0L)
            val fraction = if (limitMillis > 0) (used.toFloat() / limitMillis).coerceIn(0f, 1f) else 0f
            val color = networkBrandColor(network)

            Card(
                onClick = { onOpenNetwork(network) },
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        NetworkBadge(network)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = networkDisplayName(network),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = if (networkAccounts.isEmpty()) {
                                    stringResource(R.string.no_accounts)
                                } else {
                                    val label = defaultAccount?.label ?: ""
                                    if (networkAccounts.size > 1) {
                                        "$label · " + stringResource(R.string.account_count, networkAccounts.size)
                                    } else {
                                        label
                                    }
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = formatClock(remaining),
                                style = MaterialTheme.typography.titleLarge,
                                color = if (remaining <= 0) MaterialTheme.colorScheme.error else color,
                            )
                            Text(
                                text = stringResource(R.string.per_network, settings.limitFor(network)),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    LinearProgressIndicator(
                        progress = { fraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp),
                        color = if (remaining <= 0) MaterialTheme.colorScheme.error else color,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (networkAccounts.isEmpty()) {
                            TextButton(onClick = { onManageAccounts(network) }) {
                                Text(stringResource(R.string.add_first_account))
                            }
                        } else {
                            TextButton(onClick = { onManageAccounts(network) }) {
                                Text(stringResource(R.string.open_accounts))
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        if (networkAccounts.size > 1) {
                            Text(
                                text = stringResource(R.string.account_count, networkAccounts.size),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        if (!settings.onboardingDismissed) {
            item {
                SectionCard(
                    title = stringResource(R.string.setup_title),
                    subtitle = stringResource(R.string.setup_desc),
                ) {
                    Button(
                        onClick = { openSystemLinkSettings() },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.open_link_settings))
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.setup_share_title) + ": " +
                            stringResource(R.string.setup_share_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    TextButton(
                        onClick = { vm.dismissOnboarding() },
                        modifier = Modifier.align(Alignment.End),
                    ) {
                        Text(stringResource(R.string.dismiss))
                    }
                }
            }
        }

        item {
            Card(
                onClick = onOpenInbox,
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .then(
                                Modifier.background(
                                    color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(14.dp),
                                )
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("↗", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.secondary)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.saved_links),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = if (links.isEmpty()) {
                                stringResource(R.string.empty_inbox)
                            } else {
                                links.first().url
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = links.size.toString(),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        item {
            SectionCard(title = stringResource(R.string.paste_link)) {
                OutlinedTextField(
                    value = pasted,
                    onValueChange = { pasted = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(stringResource(R.string.paste_link_hint)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    shape = RoundedCornerShape(14.dp),
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        onOpenLink(pasted)
                        pasted = ""
                    },
                    enabled = pasted.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.open_link))
                }
            }
        }

        item {
            Text(
                text = stringResource(R.string.share_tip),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }
}

@Composable
fun networkDisplayName(network: SocialNetwork): String = when (network) {
    SocialNetwork.FACEBOOK -> stringResource(R.string.network_facebook)
    SocialNetwork.INSTAGRAM -> stringResource(R.string.network_instagram)
    SocialNetwork.TIKTOK -> stringResource(R.string.network_tiktok)
    SocialNetwork.X -> stringResource(R.string.network_x)
}
