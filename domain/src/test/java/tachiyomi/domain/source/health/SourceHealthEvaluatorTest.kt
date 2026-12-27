package tachiyomi.domain.source.health

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class SourceHealthEvaluatorTest {

    private val evaluator = SourceHealthEvaluator(FakeSourceObservationRepository)
    private val now = 10L * DAY_MS

    @Test
    fun `single timeout is insufficient to declare source failure`() {
        val assessment = evaluator.evaluate(
            listOf(event("timeout", failureClass = SourceFailureClass.TIMEOUT)),
            now,
        ).single()

        assessment.status shouldBe SourceHealthStatus.UNKNOWN
        assessment.confidence shouldBe SourceHealthConfidence.LOW
    }

    @Test
    fun `repeated timeouts are degraded but not high confidence source failure`() {
        val events = listOf(
            event("timeout-1", at = now - 2_000, failureClass = SourceFailureClass.TIMEOUT),
            event("timeout-2", at = now - 1_000, failureClass = SourceFailureClass.TIMEOUT),
            event("timeout-3", at = now, failureClass = SourceFailureClass.TIMEOUT),
        )

        val assessment = evaluator.evaluate(events, now).single()

        assessment.status shouldBe SourceHealthStatus.DEGRADED
        assessment.confidence shouldBe SourceHealthConfidence.MEDIUM
    }

    @Test
    fun `repeated operation-specific parse failures indicate source failure`() {
        val events = listOf(
            event("parse-1", at = now - 2_000, failureClass = SourceFailureClass.PARSE_FAILURE),
            event("parse-2", at = now - 1_000, failureClass = SourceFailureClass.PARSE_FAILURE),
            event("parse-3", at = now, failureClass = SourceFailureClass.PARSE_FAILURE),
        )

        val assessment = evaluator.evaluate(events, now).single()

        assessment.status shouldBe SourceHealthStatus.SOURCE_FAILURE
        assessment.confidence shouldBe SourceHealthConfidence.MEDIUM
    }

    @Test
    fun `access denied on one network and success on another indicates network restriction`() {
        val vpnOff = NetworkContextSnapshot(NetworkTransport.WIFI, false, true, null)
        val vpnOn = NetworkContextSnapshot(NetworkTransport.VPN, true, true, null)
        val events = listOf(
            event(
                "denied",
                at = now - 1_000,
                failureClass = SourceFailureClass.HTTP_ACCESS_DENIED,
                networkContext = vpnOff,
            ),
            event(
                "success",
                outcome = SourceOperationOutcome.SUCCESS,
                failureClass = null,
                at = now,
                networkContext = vpnOn,
            ),
        )

        val assessments = evaluator.evaluate(events, now)

        assessments.map { it.status }.toSet() shouldBe setOf(SourceHealthStatus.NETWORK_RESTRICTED)
    }

    @Test
    fun `cached page list does not count as live network success`() {
        val cached = event(
            "cached",
            outcome = SourceOperationOutcome.SUCCESS,
            failureClass = null,
            origin = ObservationOrigin.CACHE,
        )

        evaluator.evaluate(listOf(cached), now) shouldBe emptyList()
    }

    @Test
    fun `image decode failure remains separate from healthy chapter list`() {
        val chapterSuccess = event(
            "chapters",
            operation = SourceOperation.CHAPTER_LIST,
            outcome = SourceOperationOutcome.SUCCESS,
            failureClass = null,
        )
        val decodeFailure = event(
            "decode",
            operation = SourceOperation.IMAGE_DECODE,
            outcome = SourceOperationOutcome.FAILURE,
            failureClass = SourceFailureClass.IMAGE_DECODE_FAILURE,
            origin = ObservationOrigin.LOCAL,
        )

        val assessments = evaluator.evaluate(listOf(chapterSuccess, decodeFailure), now)

        assessments.single { it.operation == SourceOperation.CHAPTER_LIST }.status shouldBe
            SourceHealthStatus.HEALTHY
        assessments.single { it.operation == SourceOperation.IMAGE_DECODE }.status shouldBe
            SourceHealthStatus.UNKNOWN
    }

    @Test
    fun `old failures do not combine with one fresh failure to declare source failure`() {
        val events = listOf(
            event("old-1", at = now - 2L * DAY_MS, failureClass = SourceFailureClass.PARSE_FAILURE),
            event("old-2", at = now - 2L * DAY_MS + 1_000, failureClass = SourceFailureClass.PARSE_FAILURE),
            event("old-3", at = now - 2L * DAY_MS + 2_000, failureClass = SourceFailureClass.PARSE_FAILURE),
            event("fresh", at = now, failureClass = SourceFailureClass.PARSE_FAILURE),
        )

        val assessment = evaluator.evaluate(events, now).single()

        assessment.status shouldBe SourceHealthStatus.UNKNOWN
        assessment.evidenceEventIds shouldBe listOf("fresh")
    }

    @Test
    fun `older success does not imply current network restriction after later failure`() {
        val vpnOff = NetworkContextSnapshot(NetworkTransport.WIFI, false, true, null)
        val vpnOn = NetworkContextSnapshot(NetworkTransport.VPN, true, true, null)
        val events = listOf(
            event(
                "denied",
                at = now,
                failureClass = SourceFailureClass.HTTP_ACCESS_DENIED,
                networkContext = vpnOff,
            ),
            event(
                "old-success",
                outcome = SourceOperationOutcome.SUCCESS,
                failureClass = null,
                at = now - 2_000,
                networkContext = vpnOn,
            ),
            event(
                "later-timeout",
                failureClass = SourceFailureClass.TIMEOUT,
                at = now - 1_000,
                networkContext = vpnOn,
            ),
        )

        evaluator.evaluate(events, now).any { it.status == SourceHealthStatus.NETWORK_RESTRICTED } shouldBe false
    }

    @Test
    fun `stale access denied does not restrict a fresh successful network context`() {
        val vpnOff = NetworkContextSnapshot(NetworkTransport.WIFI, false, true, null)
        val vpnOn = NetworkContextSnapshot(NetworkTransport.VPN, true, true, null)
        val events = listOf(
            event(
                "stale-denied",
                at = now - 2L * DAY_MS,
                failureClass = SourceFailureClass.HTTP_ACCESS_DENIED,
                networkContext = vpnOff,
            ),
            event(
                "fresh-success",
                outcome = SourceOperationOutcome.SUCCESS,
                failureClass = null,
                at = now,
                networkContext = vpnOn,
            ),
        )

        evaluator.evaluate(events, now).any { it.status == SourceHealthStatus.NETWORK_RESTRICTED } shouldBe false
    }

    @Test
    fun `stale evidence is reported as unknown`() {
        val assessment = evaluator.evaluate(
            listOf(event("old", at = now - DAY_MS - 1)),
            now,
        ).single()

        assessment.status shouldBe SourceHealthStatus.UNKNOWN
        assessment.isStale shouldBe true
    }

    private fun event(
        id: String,
        operation: SourceOperation = SourceOperation.MANGA_SEARCH,
        outcome: SourceOperationOutcome = SourceOperationOutcome.FAILURE,
        failureClass: SourceFailureClass? = SourceFailureClass.TIMEOUT,
        at: Long = now,
        networkContext: NetworkContextSnapshot? = NetworkContextSnapshot(
            NetworkTransport.WIFI,
            false,
            true,
            null,
        ),
        origin: ObservationOrigin = ObservationOrigin.NETWORK,
    ) = SourceHealthEvent(
        eventId = id,
        correlationId = "correlation-$id",
        sourceId = SOURCE_ID,
        extensionId = "test.extension",
        operation = operation,
        occurredAtEpochMs = at,
        durationMs = 100,
        outcome = outcome,
        failureClass = failureClass,
        httpStatusCode = null,
        exceptionType = null,
        networkContext = networkContext,
        cacheContext = null,
        attemptNumber = 1,
        origin = origin,
    )

    private object FakeSourceObservationRepository : SourceObservationRepository {
        override suspend fun record(event: SourceHealthEvent) = Unit
        override suspend fun recordBatch(events: List<SourceHealthEvent>) = Unit
        override suspend fun getRecent(limit: Long): List<SourceHealthEvent> = emptyList()
        override suspend fun getRecentForSources(
            sourceIds: List<Long>,
            limit: Long,
        ): List<SourceHealthEvent> = emptyList()
        override suspend fun prune(nowEpochMs: Long) = Unit
        override suspend fun clearAll() = Unit
    }

    private companion object {
        const val SOURCE_ID = 42L
        const val DAY_MS = 24L * 60 * 60 * 1_000
    }
}
