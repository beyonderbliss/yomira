package eu.kanade.tachiyomi.source.health

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CancellationException
import tachiyomi.domain.source.health.CacheContext
import tachiyomi.domain.source.health.NetworkContextProvider
import tachiyomi.domain.source.health.ObservationOrigin
import tachiyomi.domain.source.health.SourceFailureClass
import tachiyomi.domain.source.health.SourceHealthEvent
import tachiyomi.domain.source.health.SourceObservation
import tachiyomi.domain.source.health.SourceObservationRepository
import tachiyomi.domain.source.health.SourceOperation
import tachiyomi.domain.source.health.SourceOperationOutcome
import java.util.UUID

/**
 * Coordinates event creation, network-context capture, and local persistence.
 *
 * Observation is best-effort: storage or context collection errors never
 * propagate into the source/reader operation. Coroutine cancellation is
 * deliberately preserved.
 */
@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
class SourceObservationService(
    private val repository: SourceObservationRepository,
    private val networkContextProvider: NetworkContextProvider,
) : SourceObservation {

    /**
     * Create and persist an event with generated identifiers and timestamp.
     * Supply the same [correlationId] for operations belonging to one flow.
     */
    override suspend fun observe(
        operation: SourceOperation,
        outcome: SourceOperationOutcome,
        origin: ObservationOrigin,
        sourceId: Long?,
        extensionId: String?,
        correlationId: String,
        durationMs: Long?,
        failureClass: SourceFailureClass?,
        httpStatusCode: Int?,
        exceptionType: String?,
        cacheContext: CacheContext?,
        attemptNumber: Int,
    ) {
        val networkContext = if (origin == ObservationOrigin.NETWORK) {
            captureNetworkContext()
        } else {
            null
        }

        // Event validation is diagnostic work too. Invalid optional observation
        // data must not escape into and fail the source/reader operation.
        val event = try {
            SourceHealthEvent(
                eventId = newId(),
                correlationId = correlationId,
                sourceId = sourceId,
                extensionId = extensionId,
                operation = operation,
                occurredAtEpochMs = System.currentTimeMillis(),
                durationMs = durationMs,
                outcome = outcome,
                failureClass = failureClass,
                httpStatusCode = httpStatusCode,
                exceptionType = exceptionType,
                networkContext = networkContext,
                cacheContext = cacheContext,
                attemptNumber = attemptNumber,
                origin = origin,
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            return
        }

        persistSafely(event)
    }

    override suspend fun record(event: SourceHealthEvent) {
        val enrichedEvent = if (
            event.origin == ObservationOrigin.NETWORK &&
            event.networkContext == null
        ) {
            event.copy(networkContext = captureNetworkContext())
        } else {
            event
        }

        persistSafely(enrichedEvent)
    }

    /**
     * Apply the local retention policy. Call once during app startup without
     * blocking the main thread.
     */
    suspend fun initialize() {
        try {
            repository.prune(System.currentTimeMillis())
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Diagnostics maintenance must never prevent app startup.
        }
    }

    private fun captureNetworkContext() = try {
        networkContextProvider.snapshot()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }

    private suspend fun persistSafely(event: SourceHealthEvent) {
        try {
            repository.record(event)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Source observation is deliberately non-blocking for core flows.
        }
    }

    private companion object {
        fun newId(): String = UUID.randomUUID().toString()
    }
}
