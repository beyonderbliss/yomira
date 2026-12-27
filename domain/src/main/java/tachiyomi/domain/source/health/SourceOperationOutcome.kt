package tachiyomi.domain.source.health

/**
 * The observed result of one operation.
 *
 * Cache use is described by [ObservationOrigin] and [CacheContext], rather
 * than being treated as a separate success or failure outcome.
 */
enum class SourceOperationOutcome {
    SUCCESS,
    FAILURE,
    CANCELLED,
    SKIPPED,
    UNKNOWN,
}
