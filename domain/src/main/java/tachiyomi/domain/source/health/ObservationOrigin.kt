package tachiyomi.domain.source.health

/**
 * The layer that produced the observed result.
 */
enum class ObservationOrigin {
    NETWORK,
    CACHE,
    LOCAL,
    UNKNOWN,
}
