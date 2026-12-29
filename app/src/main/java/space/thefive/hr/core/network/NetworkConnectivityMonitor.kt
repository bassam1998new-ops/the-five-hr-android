package space.thefive.hr.core.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import space.thefive.hr.R
import space.thefive.hr.ui.components.FiveGlyph
import space.thefive.hr.ui.components.fiveHrStringResource as stringResource
import space.thefive.hr.ui.theme.FiveHrPalette
import space.thefive.hr.ui.theme.FiveHrTheme

/**
 * Observes live Android network availability safely without crashing in JVM/Robolectric tests.
 */
@Composable
fun rememberIsOffline(): Boolean {
    val context = LocalContext.current
    val isRobolectric = remember { Build.FINGERPRINT.equals("robolectric", ignoreCase = true) }
    var isOffline by remember { mutableStateOf(false) }

    DisposableEffect(context, isRobolectric) {
        if (isRobolectric) {
            onDispose {}
        } else {
            val cm = runCatching {
                context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            }.getOrNull()

            fun checkConnected(): Boolean {
                val active = runCatching { cm?.activeNetwork }.getOrNull() ?: return false
                val caps = runCatching { cm?.getNetworkCapabilities(active) }.getOrNull() ?: return false
                return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            }

            isOffline = cm != null && !checkConnected()

            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    isOffline = false
                }

                override fun onLost(network: Network) {
                    isOffline = !checkConnected()
                }

                override fun onCapabilitiesChanged(
                    network: Network,
                    networkCapabilities: NetworkCapabilities,
                ) {
                    isOffline = !networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                }
            }

            val registered = runCatching {
                val request = NetworkRequest.Builder()
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .build()
                cm?.registerNetworkCallback(request, callback)
                true
            }.getOrDefault(false)

            onDispose {
                if (registered) {
                    runCatching { cm?.unregisterNetworkCallback(callback) }
                }
            }
        }
    }

    return isOffline
}

/**
 * Prototype v13 global offline banner (`parts.js` `OFFL`).
 */
@Composable
fun FiveOfflineBanner(
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(FiveHrPalette.ProtoBlack)
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag("global_offline_banner"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        FiveGlyph(
            name = "alert",
            modifier = Modifier.size(16.dp),
            tint = FiveHrPalette.Surface,
        )
        Text(
            text = stringResource(R.string.v13_offline_banner),
            style = FiveHrTheme.textStyles.smallBold,
            color = FiveHrPalette.Surface,
            modifier = Modifier.weight(1f),
        )
    }
}
