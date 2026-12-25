package tachiyomi.domain.source.health

/**
 * Write-only observation contract used by application integration points.
 *
 * Implementations must be best-effort: failure to persist diagnostics must
 * never change or fail the reader/source operation being observed.
 */
interface SourceObservation {
    suspend fun observe(
        operation: SourceOperation,
        outcome: SourceOperationOutcome,
        origin: ObservationOrigin,
        sourceId: Long? = null,
        extensionId: String? = null,
        correlationId: String,
        durationMs: Long? = null,
        failureClass: SourceFailureClass? = null,
        httpStatusCode: Int? = null,
        exceptionType: String? = null,
        cacheContext: CacheContext? = null,
        attemptNumber: Int = 1,
    )

    suspend fun record(event: SourceHealthEvent)
}
