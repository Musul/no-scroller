package com.noscroller.app.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

    ExpressiveBackground {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = 12.dp,
                bottom = 40.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                HomeHeader(onOpenSettings)
            }

            item {
                StaggeredAppear(0) {
                    TimerHeroCard(
                        totalRemaining = totalRemaining,
                        totalUsed = totalUsed,
                        totalBudget = totalBudget,
                        networkCount = SocialNetwork.entries.size,
                    )
                }
            }

            item {
                StaggeredAppear(1) {
                    ExpressiveSectionTitle(
                        title = stringResource(R.string.your_networks),
                        subtitle = stringResource(R.string.daily_budget),
                        trailing = {
                            AccentPill(
                                text = stringResource(
                                    R.string.networks_count,
                                    SocialNetwork.entries.size,
                                ),
                            )
                        },
                    )
                }
            }

            itemsIndexed(
                items = SocialNetwork.entries,
                key = { _, network -> network.key },
            ) { index, network ->
                val networkAccounts = accounts.filter { it.network == network }
                val limitMillis = settings.limitFor(network) * 60_000L
                val used = if (usage.date == today) usage.usedMillis(network) else 0L
                val remaining = (limitMillis - used).coerceAtLeast(0L)
                val fraction = if (limitMillis > 0) {
                    used.toFloat() / limitMillis.toFloat()
                } else {
                    0f
                }
                StaggeredAppear(index + 2) {
                    NetworkCard(
                        network = network,
                        accountCount = networkAccounts.size,
                        accountLabel = (networkAccounts.firstOrNull { it.isDefault }
                            ?: networkAccounts.firstOrNull())?.label,
                        remaining = remaining,
                        limitMinutes = settings.limitFor(network),
                        progress = fraction,
                        onClick = { onOpenNetwork(network) },
                        onManage = { onManageAccounts(network) },
                    )
                }
            }

            item {
                StaggeredAppear(6) {
                    SavedLinksCard(
                        count = links.size,
                        latest = links.firstOrNull()?.title ?: links.firstOrNull()?.url,
                        onClick = onOpenInbox,
                    )
                }
            }

            item {
                StaggeredAppear(7) {
                    PasteLinkCard(
                        value = pasted,
                        onValueChange = { pasted = it },
                        onOpen = {
                            onOpenLink(pasted)
                            pasted = ""
                        },
                    )
                }
            }

            if (!settings.onboardingDismissed) {
                item {
                    StaggeredAppear(8) {
                        SectionCard(
                            title = stringResource(R.string.setup_title),
                            subtitle = stringResource(R.string.setup_desc),
                        ) {
                            ExpressiveButton(
                                text = stringResource(R.string.open_link_settings),
                                onClick = { openSystemLinkSettings() },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = stringResource(R.string.setup_share_title) + ": " +
                                    stringResource(R.string.setup_share_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(6.dp))
                            TextButton(
                                onClick = { vm.dismissOnboarding() },
                                modifier = Modifier.align(Alignment.End),
                            ) {
                                Text(stringResource(R.string.dismiss))
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    text = stringResource(R.string.share_tip),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun HomeHeader(onOpenSettings: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.home_kicker),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                letterSpacing = 1.4.sp,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.home_title),
                style = MaterialTheme.typography.displayMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = stringResource(R.string.home_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        FilledTonalIconButton(
            onClick = onOpenSettings,
            shape = CircleShape,
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ),
        ) {
            Icon(
                imageVector = Icons.Default.Settings,
                contentDescription = stringResource(R.string.settings),
            )
        }
    }
}

@Composable
private fun TimerHeroCard(
    totalRemaining: Long,
    totalUsed: Long,
    totalBudget: Long,
    networkCount: Int,
) {
    val fraction = if (totalBudget > 0) {
        (totalUsed.toFloat() / totalBudget.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val primaryContainer = MaterialTheme.colorScheme.primaryContainer
    val onPrimaryContainer = MaterialTheme.colorScheme.onPrimaryContainer
    ExpressiveCard(
        containerColor = primaryContainer,
        contentColor = onPrimaryContainer,
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
        ),
    ) {
        Column(Modifier.padding(24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AccentPill(
                    text = stringResource(R.string.today),
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = stringResource(R.string.networks_count, networkCount),
                    style = MaterialTheme.typography.labelMedium,
                    color = onPrimaryContainer.copy(alpha = 0.75f),
                )
            }
            Spacer(Modifier.height(12.dp))
            AnimatedClockText(
                text = formatClock(totalRemaining),
                color = onPrimaryContainer,
                fontSize = 48.sp,
            )
            Text(
                text = stringResource(R.string.time_left_today, formatMinutes(totalRemaining)),
                style = MaterialTheme.typography.bodyMedium,
                color = onPrimaryContainer.copy(alpha = 0.78f),
            )
            Spacer(Modifier.height(18.dp))
            ExpressiveProgressBar(
                progress = fraction,
                color = MaterialTheme.colorScheme.primary,
                trackColor = onPrimaryContainer.copy(alpha = 0.12f),
            )
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.used_today, formatMinutes(totalUsed)),
                    style = MaterialTheme.typography.labelLarge,
                    color = onPrimaryContainer,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = stringResource(R.string.daily_limit),
                    style = MaterialTheme.typography.labelMedium,
                    color = onPrimaryContainer.copy(alpha = 0.7f),
                )
            }
        }
    }
}

@Composable
private fun NetworkCard(
    network: SocialNetwork,
    accountCount: Int,
    accountLabel: String?,
    remaining: Long,
    limitMinutes: Int,
    progress: Float,
    onClick: () -> Unit,
    onManage: () -> Unit,
) {
    val brand = networkBrandColor(network)
    ExpressiveCard(onClick = onClick) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                NetworkBadge(network, 48)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = networkDisplayName(network),
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        text = accountLabel ?: stringResource(R.string.no_accounts),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    AnimatedClockText(
                        text = formatClock(remaining),
                        color = if (remaining <= 0) MaterialTheme.colorScheme.error else brand,
                        fontSize = 24.sp,
                    )
                    Text(
                        text = stringResource(R.string.per_network, limitMinutes),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            ExpressiveProgressBar(
                progress = progress,
                color = if (remaining <= 0) MaterialTheme.colorScheme.error else brand,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onManage) {
                    Text(stringResource(R.string.open_accounts))
                }
                Spacer(Modifier.weight(1f))
                if (accountCount > 1) {
                    AccentPill(
                        text = stringResource(R.string.account_count, accountCount),
                        color = brand,
                    )
                } else {
                    Text(
                        text = "›",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun SavedLinksCard(
    count: Int,
    latest: String?,
    onClick: () -> Unit,
) {
    ExpressiveCard(onClick = onClick) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .background(
                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.14f),
                        RoundedCornerShape(18.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "↗",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.saved_links),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = latest ?: stringResource(R.string.empty_inbox),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            AccentPill(
                text = count.toString(),
                color = MaterialTheme.colorScheme.secondary,
            )
        }
    }
}

@Composable
private fun PasteLinkCard(
    value: String,
    onValueChange: (String) -> Unit,
    onOpen: () -> Unit,
) {
    SectionCard(title = stringResource(R.string.paste_link)) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(stringResource(R.string.paste_link_hint)) },
            singleLine = true,
            shape = RoundedCornerShape(18.dp),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
        )
        Spacer(Modifier.height(12.dp))
        ExpressiveButton(
            text = stringResource(R.string.open_link),
            onClick = onOpen,
            enabled = value.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
fun networkDisplayName(network: SocialNetwork): String = when (network) {
    SocialNetwork.FACEBOOK -> stringResource(R.string.network_facebook)
    SocialNetwork.INSTAGRAM -> stringResource(R.string.network_instagram)
    SocialNetwork.TIKTOK -> stringResource(R.string.network_tiktok)
    SocialNetwork.X -> stringResource(R.string.network_x)
}
