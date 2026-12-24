package tachiyomi.domain.source.health

/**
 * Cache facts associated with an observed operation.
 *
 * Cache failures are represented by FAILURE with CACHE_FAILURE. A cache miss
 * is not a source failure and must not be interpreted as one.
 */
data class CacheContext(
    val used: Boolean,
    val cacheHit: Boolean?,
)
