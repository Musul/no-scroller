package com.noscroller.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.noscroller.app.R
import com.noscroller.app.data.SocialNetwork

/**
 * Shown when a network's daily budget is spent.
 *
 * Nothing social opens while this is up: not the viewer, not a browser tab, not
 * a link that arrived from WhatsApp.
 */
@Composable
fun LockedScreen(
    network: SocialNetwork,
    limitMinutes: Int,
    onBackHome: () -> Unit,
    onOpenInbox: (() -> Unit)? = null,
) {
    ExpressiveBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(28.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            NetworkBadge(network, 72)
            Spacer(Modifier.height(22.dp))
            Text(
                text = stringResource(R.string.limit_screen_title, networkDisplayName(network)),
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.locked_body, limitMinutes),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.locked_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(26.dp))
            ExpressiveButton(
                text = stringResource(R.string.back_home),
                onClick = onBackHome,
                modifier = Modifier.fillMaxWidth(),
            )
            if (onOpenInbox != null) {
                Spacer(Modifier.height(8.dp))
                ExpressiveOutlinedButton(
                    text = stringResource(R.string.saved_links),
                    onClick = onOpenInbox,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
