package eu.kanade.tachiyomi.source.health

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.core.content.getSystemService
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.tachiyomi.network.NetworkPreferences
import tachiyomi.domain.source.health.NetworkContextProvider
import tachiyomi.domain.source.health.NetworkContextSnapshot
import tachiyomi.domain.source.health.NetworkTransport

/**
 * Reads the active Android network and Yomira/Mihon DoH preference.
 *
 * VPN is recorded as device-level context only. It is not evidence that a
 * particular extension request traversed the VPN tunnel.
 */
@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
class AndroidNetworkContextProvider(
    private val context: Context,
    private val networkPreferences: NetworkPreferences,
) : NetworkContextProvider {

    override fun snapshot(): NetworkContextSnapshot {
        val dohProviderId = networkPreferences.dohProvider.get().toDohProviderId()
        val connectivityManager = context.getSystemService<ConnectivityManager>()

        val capabilities = runCatching {
            val manager = connectivityManager ?: return@runCatching null
            val activeNetwork = manager.activeNetwork ?: return@runCatching null
            manager.getNetworkCapabilities(activeNetwork)
        }.getOrNull()

        if (capabilities == null) {
            return NetworkContextSnapshot(
                transport = NetworkTransport.UNKNOWN,
                isVpnActive = null,
                isValidated = null,
                dohConfigured = dohProviderId != null,
                dohProviderId = dohProviderId,
            )
        }

        val isVpnActive = capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
        val transport = when {
            isVpnActive -> NetworkTransport.VPN
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkTransport.WIFI
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkTransport.CELLULAR
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkTransport.ETHERNET
            else -> NetworkTransport.OTHER
        }

        return NetworkContextSnapshot(
            transport = transport,
            isVpnActive = isVpnActive,
            isValidated = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED),
            dohConfigured = dohProviderId != null,
            dohProviderId = dohProviderId,
        )
    }
}

private fun Int.toDohProviderId(): String? = when (this) {
    1 -> "cloudflare"
    2 -> "google"
    3 -> "adguard"
    4 -> "quad9"
    5 -> "alidns"
    6 -> "dnspod"
    7 -> "360"
    8 -> "quad101"
    9 -> "mullvad"
    10 -> "controld"
    11 -> "njalla"
    12 -> "shecan"
    else -> null
}
