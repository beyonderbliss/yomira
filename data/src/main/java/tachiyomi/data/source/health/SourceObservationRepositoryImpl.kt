package tachiyomi.data.source.health

import app.cash.sqldelight.async.coroutines.awaitAsList
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import tachiyomi.data.Database
import tachiyomi.domain.source.health.SourceHealthEvent
import tachiyomi.domain.source.health.SourceObservationRepository

@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
class SourceObservationRepositoryImpl(
    private val database: Database,
) : SourceObservationRepository {

    override suspend fun record(event: SourceHealthEvent) {
        database.source_health_eventQueries.insertEvent(
            eventId = event.eventId,
            correlationId = event.correlationId,
            sourceId = event.sourceId,
            extensionId = event.extensionId,
            operation = event.operation.name,
            occurredAtEpochMs = event.occurredAtEpochMs,
            durationMs = event.durationMs,
            outcome = event.outcome.name,
            failureClass = event.failureClass?.name,
            httpStatusCode = event.httpStatusCode?.toLong(),
            exceptionType = event.exceptionType,
            networkTransport = event.networkContext?.transport?.name,
            isVpnActive = event.networkContext?.isVpnActive,
            isNetworkValidated = event.networkContext?.isValidated,
            isDohConfigured = event.networkContext?.dohConfigured,
            dohProviderId = event.networkContext?.dohProviderId,
            cacheUsed = event.cacheContext?.used,
            cacheHit = event.cacheContext?.cacheHit,
            attemptNumber = event.attemptNumber.toLong(),
            origin = event.origin.name,
        )
    }

    override suspend fun recordBatch(events: List<SourceHealthEvent>) {
        // Keep writes bounded and simple. The caller treats diagnostics as
        // best-effort; a partial batch must never affect the reader operation.
        events.forEach { record(it) }
    }

    override suspend fun getRecent(limit: Long): List<SourceHealthEvent> {
        require(limit in 1..MAX_READ_LIMIT) {
            "limit must be between 1 and $MAX_READ_LIMIT"
        }

        return database.source_health_eventQueries
            .getRecentEvents(limit, SourceHealthEventMapper::map)
            .awaitAsList()
    }

    override suspend fun getRecentForSources(sourceIds: List<Long>, limit: Long): List<SourceHealthEvent> {
        require(sourceIds.isNotEmpty()) { "sourceIds must not be empty" }
        require(limit in 1..MAX_READ_LIMIT) {
            "limit must be between 1 and $MAX_READ_LIMIT"
        }

        return database.source_health_eventQueries
            .getRecentEventsForSources(sourceIds, limit, SourceHealthEventMapper::map)
            .awaitAsList()
    }

    override suspend fun prune(nowEpochMs: Long) {
        val cutoffEpochMs = (nowEpochMs - RETENTION_AGE_MS).coerceAtLeast(0L)
        database.source_health_eventQueries.deleteOlderThan(cutoffEpochMs)
        database.source_health_eventQueries.deleteExcessEvents(MAX_RETAINED_EVENTS)
    }

    override suspend fun clearAll() {
        database.source_health_eventQueries.deleteAllEvents()
    }

    private companion object {
        const val MAX_READ_LIMIT = 1_000L
        const val RETENTION_AGE_MS = 30L * 24 * 60 * 60 * 1_000
        const val MAX_RETAINED_EVENTS = 10_000L
    }
}
