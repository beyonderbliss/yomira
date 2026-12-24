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

    suspend fun clearAll()
}
