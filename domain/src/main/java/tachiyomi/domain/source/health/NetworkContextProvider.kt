package tachiyomi.domain.source.health

/**
 * Captures device network configuration for source-health observations.
 *
 * The snapshot describes the device's active network and app preferences;
 * it does not prove the route used by an individual source request.
 */
interface NetworkContextProvider {
    fun snapshot(): NetworkContextSnapshot
}
