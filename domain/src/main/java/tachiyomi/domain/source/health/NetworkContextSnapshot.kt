package tachiyomi.domain.source.health

/**
 * Network facts observed around an operation.
 *
 * VPN state is contextual only. It does not prove that a particular request
 * traversed the VPN tunnel.
 */
data class NetworkContextSnapshot(
    val transport: NetworkTransport,
    val isVpnActive: Boolean?,
    val isValidated: Boolean?,
    val dohConfigured: Boolean?,
    val dohProviderId: String? = null,
)

enum class NetworkTransport {
    WIFI,
    CELLULAR,
    ETHERNET,
    VPN,
    OTHER,
    UNKNOWN,
}
