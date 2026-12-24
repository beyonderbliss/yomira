package tachiyomi.domain.source.health

/**
 * Write-only observation contract used by application integration points.
 *
 * Implementations must be best-effort: failure to persist diagnostics must
 * never change or fail the reader/source operation being observed.
 */
interface SourceObservation {
    suspend fun record(event: SourceHealthEvent)
}
