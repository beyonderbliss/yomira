package eu.kanade.tachiyomi.source.health

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import tachiyomi.domain.source.health.NetworkContextProvider
import tachiyomi.domain.source.health.NetworkContextSnapshot
import tachiyomi.domain.source.health.NetworkTransport
import tachiyomi.domain.source.health.ObservationOrigin
import tachiyomi.domain.source.health.SourceHealthEvent
import tachiyomi.domain.source.health.SourceObservationRepository
import tachiyomi.domain.source.health.SourceOperation
import tachiyomi.domain.source.health.SourceOperationOutcome

class SourceObservationServiceTest {

    @Test
    fun `invalid event data does not escape into observed operation`() = runBlocking {
        val repository = FakeRepository()
        val service = service(repository)

        service.observe(
            operation = SourceOperation.MANGA_SEARCH,
            outcome = SourceOperationOutcome.FAILURE,
            origin = ObservationOrigin.LOCAL,
            correlationId = "search-1",
            // FAILURE requires a failure class. The invalid observation is dropped.
            failureClass = null,
        )

        assertNull(repository.recordedEvent)
    }

    @Test
    fun `network context cancellation is preserved`() {
        val service = SourceObservationService(
            repository = FakeRepository(),
            networkContextProvider = object : NetworkContextProvider {
                override fun snapshot(): NetworkContextSnapshot {
                    throw CancellationException("cancelled")
                }
            },
        )

        assertThrows(CancellationException::class.java) {
            runBlocking {
                service.observe(
                    operation = SourceOperation.MANGA_SEARCH,
                    outcome = SourceOperationOutcome.SUCCESS,
                    origin = ObservationOrigin.NETWORK,
                    correlationId = "search-2",
                )
            }
        }
    }

    @Test
    fun `repository failure does not escape into observed operation`() = runBlocking {
        val repository = FakeRepository().apply {
            recordFailure = IllegalStateException("database unavailable")
        }
        val service = service(repository)

        service.observe(
            operation = SourceOperation.MANGA_SEARCH,
            outcome = SourceOperationOutcome.SUCCESS,
            origin = ObservationOrigin.LOCAL,
            correlationId = "search-3",
        )

        assertNull(repository.recordedEvent)
    }

    @Test
    fun `valid network observation persists captured context`() = runBlocking {
        val repository = FakeRepository()
        val service = service(repository)

        service.observe(
            operation = SourceOperation.MANGA_SEARCH,
            outcome = SourceOperationOutcome.SUCCESS,
            origin = ObservationOrigin.NETWORK,
            correlationId = "search-4",
        )

        assertEquals(NetworkTransport.WIFI, repository.recordedEvent?.networkContext?.transport)
        assertEquals("search-4", repository.recordedEvent?.correlationId)
    }

    private fun service(repository: FakeRepository) = SourceObservationService(
        repository = repository,
        networkContextProvider = object : NetworkContextProvider {
            override fun snapshot() = NetworkContextSnapshot(
                transport = NetworkTransport.WIFI,
                isVpnActive = false,
                isValidated = true,
                dohConfigured = null,
            )
        },
    )

    private class FakeRepository : SourceObservationRepository {
        var recordedEvent: SourceHealthEvent? = null
        var recordFailure: Exception? = null

        override suspend fun record(event: SourceHealthEvent) {
            recordFailure?.let { throw it }
            recordedEvent = event
        }

        override suspend fun recordBatch(events: List<SourceHealthEvent>) {
            events.forEach { record(it) }
        }

        override suspend fun getRecent(limit: Long): List<SourceHealthEvent> = emptyList()

        override suspend fun getRecentForSources(
            sourceIds: List<Long>,
            limit: Long,
        ): List<SourceHealthEvent> = emptyList()

        override suspend fun prune(nowEpochMs: Long) = Unit

        override suspend fun clearAll() = Unit
    }
}
