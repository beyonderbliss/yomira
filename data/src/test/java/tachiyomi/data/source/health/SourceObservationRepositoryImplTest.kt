package tachiyomi.data.source.health

import app.cash.sqldelight.async.coroutines.awaitAsList
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import tachiyomi.data.Database
import tachiyomi.data.createTestDatabase
import tachiyomi.domain.source.health.CacheContext
import tachiyomi.domain.source.health.NetworkContextSnapshot
import tachiyomi.domain.source.health.NetworkTransport
import tachiyomi.domain.source.health.ObservationOrigin
import tachiyomi.domain.source.health.SourceHealthEvent
import tachiyomi.domain.source.health.SourceOperation
import tachiyomi.domain.source.health.SourceOperationOutcome

class SourceObservationRepositoryImplTest {

    private lateinit var driver: JdbcSqliteDriver
    private lateinit var database: Database
    private lateinit var repository: SourceObservationRepositoryImpl

    @BeforeEach
    fun setUp() {
        driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        database = createTestDatabase(driver)
        repository = SourceObservationRepositoryImpl(database)
    }

    @AfterEach
    fun tearDown() {
        driver.close()
    }

    @Test
    fun recordAndGetRecent_roundTripNetworkAndCacheContext() = runBlocking {
        val expected = event(
            eventId = "round-trip",
            occurredAtEpochMs = 1_700_000_000_000,
            networkContext = NetworkContextSnapshot(
                transport = NetworkTransport.WIFI,
                isVpnActive = true,
                isValidated = true,
                dohConfigured = false,
                dohProviderId = "test-provider",
            ),
            cacheContext = CacheContext(used = true, cacheHit = false),
        )

        repository.record(expected)

        assertEquals(listOf(expected), repository.getRecent(limit = 10))
    }

    @Test
    fun getRecentForSources_filtersBeforeApplyingLimit() = runBlocking {
        val unrelatedLatest = event(
            eventId = "unrelated-latest",
            occurredAtEpochMs = 1_700_000_000_002,
            sourceId = 99L,
        )
        val requestedOlder = event(
            eventId = "requested-older",
            occurredAtEpochMs = 1_700_000_000_001,
            sourceId = 42L,
        )

        repository.recordBatch(listOf(unrelatedLatest, requestedOlder))

        assertEquals(
            listOf(requestedOlder),
            repository.getRecentForSources(sourceIds = listOf(42L), limit = 1),
        )
    }

    @Test
    fun getRecent_rejectsLimitsOutsideSupportedRange() {
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { repository.getRecent(limit = 0) }
        }
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking { repository.getRecent(limit = 1_001) }
        }
    }

    @Test
    fun prune_removesEventsOlderThanThirtyDays() = runBlocking {
        val now = 1_800_000_000_000L
        val retentionMs = 30L * 24 * 60 * 60 * 1_000
        val old = event("old", now - retentionMs - 1)
        val recent = event("recent", now - retentionMs + 1)

        repository.recordBatch(listOf(old, recent))
        repository.prune(now)

        assertEquals(listOf(recent), repository.getRecent(limit = 10))
    }

    @Test
    fun prune_capsRetainedHistoryAtTenThousandEvents() = runBlocking {
        val events = List(10_001) { index ->
            event(
                eventId = "event-$index",
                occurredAtEpochMs = 1_000_000L + index,
            )
        }

        repository.recordBatch(events)
        repository.prune(nowEpochMs = 2_000_000L)

        val retained = database.source_health_eventQueries
            .getRecentEvents(20_000, SourceHealthEventMapper::map)
            .awaitAsList()

        assertEquals(10_000, retained.size)
        assertEquals("event-10000", retained.first().eventId)
        assertEquals("event-1", retained.last().eventId)
    }

    private fun event(
        eventId: String,
        occurredAtEpochMs: Long,
        networkContext: NetworkContextSnapshot? = null,
        cacheContext: CacheContext? = null,
        sourceId: Long = 42L,
    ) = SourceHealthEvent(
        eventId = eventId,
        correlationId = "correlation-$eventId",
        sourceId = sourceId,
        extensionId = "test.extension",
        operation = SourceOperation.PAGE_LIST,
        occurredAtEpochMs = occurredAtEpochMs,
        durationMs = 125L,
        outcome = SourceOperationOutcome.SUCCESS,
        failureClass = null,
        httpStatusCode = 200,
        exceptionType = null,
        networkContext = networkContext,
        cacheContext = cacheContext,
        attemptNumber = 1,
        origin = ObservationOrigin.NETWORK,
    )
}
