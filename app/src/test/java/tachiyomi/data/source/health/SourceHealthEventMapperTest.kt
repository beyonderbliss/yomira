package tachiyomi.data.source.health

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import tachiyomi.domain.source.health.CacheContext
import tachiyomi.domain.source.health.NetworkContextSnapshot
import tachiyomi.domain.source.health.NetworkTransport
import tachiyomi.domain.source.health.ObservationOrigin
import tachiyomi.domain.source.health.SourceFailureClass
import tachiyomi.domain.source.health.SourceHealthEvent
import tachiyomi.domain.source.health.SourceOperation
import tachiyomi.domain.source.health.SourceOperationOutcome

class SourceHealthEventMapperTest {

    @Test
    fun `maps every persisted event field including network and cache context`() {
        val expected = SourceHealthEvent(
            eventId = "event-1",
            correlationId = "flow-1",
            sourceId = 42L,
            extensionId = "example.extension",
            operation = SourceOperation.IMAGE_DOWNLOAD,
            occurredAtEpochMs = 1_798_000_000_000L,
            durationMs = 1_250L,
            outcome = SourceOperationOutcome.FAILURE,
            failureClass = SourceFailureClass.HTTP_ACCESS_DENIED,
            httpStatusCode = 403,
            exceptionType = "HttpException",
            networkContext = NetworkContextSnapshot(
                transport = NetworkTransport.WIFI,
                isVpnActive = true,
                isValidated = false,
                dohConfigured = true,
                dohProviderId = "provider.example",
            ),
            cacheContext = CacheContext(
                used = true,
                cacheHit = false,
            ),
            attemptNumber = 2,
            origin = ObservationOrigin.NETWORK,
        )

        val actual = SourceHealthEventMapper.map(
            eventId = expected.eventId,
            correlationId = expected.correlationId,
            sourceId = expected.sourceId,
            extensionId = expected.extensionId,
            operation = expected.operation.name,
            occurredAtEpochMs = expected.occurredAtEpochMs,
            durationMs = expected.durationMs,
            outcome = expected.outcome.name,
            failureClass = expected.failureClass?.name,
            httpStatusCode = expected.httpStatusCode?.toLong(),
            exceptionType = expected.exceptionType,
            networkTransport = expected.networkContext?.transport?.name,
            isVpnActive = expected.networkContext?.isVpnActive,
            isNetworkValidated = expected.networkContext?.isValidated,
            isDohConfigured = expected.networkContext?.dohConfigured,
            dohProviderId = expected.networkContext?.dohProviderId,
            cacheUsed = expected.cacheContext?.used,
            cacheHit = expected.cacheContext?.cacheHit,
            attemptNumber = expected.attemptNumber.toLong(),
            origin = expected.origin.name,
        )

        assertEquals(expected, actual)
    }

    @Test
    fun `preserves absent optional contexts and metadata`() {
        val actual = SourceHealthEventMapper.map(
            eventId = "event-2",
            correlationId = "flow-2",
            sourceId = null,
            extensionId = null,
            operation = SourceOperation.MANGA_SEARCH.name,
            occurredAtEpochMs = 1_798_000_000_001L,
            durationMs = null,
            outcome = SourceOperationOutcome.SUCCESS.name,
            failureClass = null,
            httpStatusCode = null,
            exceptionType = null,
            networkTransport = null,
            isVpnActive = null,
            isNetworkValidated = null,
            isDohConfigured = null,
            dohProviderId = null,
            cacheUsed = null,
            cacheHit = null,
            attemptNumber = 1L,
            origin = ObservationOrigin.LOCAL.name,
        )

        assertEquals(null, actual.sourceId)
        assertEquals(null, actual.extensionId)
        assertEquals(null, actual.durationMs)
        assertEquals(null, actual.failureClass)
        assertEquals(null, actual.networkContext)
        assertEquals(null, actual.cacheContext)
        assertEquals(ObservationOrigin.LOCAL, actual.origin)
    }
}
