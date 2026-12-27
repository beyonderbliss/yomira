package tachiyomi.domain.source.health

/**
 * Local persistence contract for source observation events.
 *
 * Implementations are responsible for durable storage and must not forward
 * event data to remote analytics services.
 */
interface SourceObservationRepository {

    suspend fun record(event: SourceHealthEvent)

    suspend fun recordBatch(events: List<SourceHealthEvent>)

    suspend fun getRecent(limit: Long): List<SourceHealthEvent>

    /**
     * Returns recent observations only for the requested source identities.
     * Filtering must happen in storage before applying [limit].
     */
    suspend fun getRecentForSources(sourceIds: List<Long>, limit: Long): List<SourceHealthEvent>

    /**
     * Apply the implementation's local retention policy using the supplied
     * current Unix epoch timestamp in milliseconds.
     */
    suspend fun prune(nowEpochMs: Long)

    suspend fun clearAll()
}
