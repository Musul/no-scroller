package com.noscroller.app.util

import android.content.Context
import com.noscroller.app.R
import com.noscroller.app.data.SocialNetwork

/**
 * Network name for places that have no Compose context (services, notifications).
 * The UI uses the composable `networkDisplayName` instead.
 */
fun networkLabel(context: Context, network: SocialNetwork): String = when (network) {
    SocialNetwork.FACEBOOK -> context.getString(R.string.network_facebook)
    SocialNetwork.INSTAGRAM -> context.getString(R.string.network_instagram)
    SocialNetwork.TIKTOK -> context.getString(R.string.network_tiktok)
    SocialNetwork.X -> context.getString(R.string.network_x)
}
