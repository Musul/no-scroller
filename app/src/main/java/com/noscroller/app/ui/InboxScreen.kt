package com.noscroller.app.ui

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.noscroller.app.MainViewModel
import com.noscroller.app.R
import com.noscroller.app.data.SavedLink
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

@Composable
fun InboxScreen(
    vm: MainViewModel,
    onBack: () -> Unit,
    onOpenLink: (SavedLink) -> Unit,
) {
    val links by vm.links.collectAsStateWithLifecycle()
    var confirmClear by remember { mutableStateOf(false) }

    ExpressiveBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
        ) {
            ScreenTopBar(
                title = stringResource(R.string.saved_links),
                subtitle = stringResource(R.string.links_inbox),
                onBack = onBack,
                actions = {
                    if (links.isNotEmpty()) {
                        TextButton(onClick = { confirmClear = true }) {
                            Text(
                                text = stringResource(R.string.clear_inbox),
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                },
            )

            if (links.isEmpty()) {
                EmptyState(
                    title = stringResource(R.string.empty_inbox),
                    body = stringResource(R.string.empty_inbox_desc),
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        start = 18.dp,
                        end = 18.dp,
                        top = 14.dp,
                        bottom = 40.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    itemsIndexed(links, key = { _, link -> link.id }) { index, link ->
                        StaggeredAppear(
                            index = index,
                            modifier = Modifier.animateItem(),
                        ) {
                            ExpressiveCard(onClick = { onOpenLink(link) }) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    link.network?.let {
                                        NetworkBadge(it, 40)
                                        Spacer(Modifier.width(10.dp))
                                    }
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = link.title ?: displayUrl(link.url),
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = displayUrl(link.url),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = DateUtils.getRelativeTimeSpanString(
                                                link.createdAt,
                                                System.currentTimeMillis(),
                                                DateUtils.MINUTE_IN_MILLIS,
                                            ).toString(),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(stringResource(R.string.clear_inbox)) },
            text = { Text(stringResource(R.string.clear_inbox_confirm)) },
            shape = MaterialTheme.shapes.extraLarge,
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmClear = false
                        vm.clearLinks()
                    },
                ) {
                    Text(
                        text = stringResource(R.string.delete),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}

private fun displayUrl(url: String): String {
    val parsed = url.toHttpUrlOrNull() ?: return url
    val path = parsed.encodedPath.takeIf { it != "/" } ?: ""
    return parsed.host + path
}
