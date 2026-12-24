package tachiyomi.data.source.health

import tachiyomi.domain.source.health.CacheContext
import tachiyomi.domain.source.health.NetworkContextSnapshot
import tachiyomi.domain.source.health.NetworkTransport
import tachiyomi.domain.source.health.ObservationOrigin
import tachiyomi.domain.source.health.SourceFailureClass
import tachiyomi.domain.source.health.SourceHealthEvent
import tachiyomi.domain.source.health.SourceOperation
import tachiyomi.domain.source.health.SourceOperationOutcome

object SourceHealthEventMapper {

    fun map(
        eventId: String,
        correlationId: String,
        sourceId: Long?,
        extensionId: String?,
        operation: String,
        occurredAtEpochMs: Long,
        durationMs: Long?,
        outcome: String,
        failureClass: String?,
        httpStatusCode: Long?,
        exceptionType: String?,
        networkTransport: String?,
        isVpnActive: Boolean?,
        isNetworkValidated: Boolean?,
        isDohConfigured: Boolean?,
        dohProviderId: String?,
        cacheUsed: Boolean?,
        cacheHit: Boolean?,
        attemptNumber: Long,
        origin: String,
    ): SourceHealthEvent = SourceHealthEvent(
        eventId = eventId,
        correlationId = correlationId,
        sourceId = sourceId,
        extensionId = extensionId,
        operation = SourceOperation.valueOf(operation),
        occurredAtEpochMs = occurredAtEpochMs,
        durationMs = durationMs,
        outcome = SourceOperationOutcome.valueOf(outcome),
        failureClass = failureClass?.let(SourceFailureClass::valueOf),
        httpStatusCode = httpStatusCode?.toInt(),
        exceptionType = exceptionType,
        networkContext = networkTransport?.let {
            NetworkContextSnapshot(
                transport = NetworkTransport.valueOf(it),
                isVpnActive = isVpnActive,
                isValidated = isNetworkValidated,
                dohConfigured = isDohConfigured,
                dohProviderId = dohProviderId,
            )
        },
        cacheContext = cacheUsed?.let {
            CacheContext(
                used = it,
                cacheHit = cacheHit,
            )
        },
        attemptNumber = attemptNumber.toInt(),
        origin = ObservationOrigin.valueOf(origin),
    )
}
