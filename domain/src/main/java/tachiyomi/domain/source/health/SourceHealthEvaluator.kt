package tachiyomi.domain.source.health

import dev.zacsweers.metro.Inject

/**
 * A deterministic assessment for one source, operation, and observed network context.
 *
 * Evidence IDs refer to immutable observation events. Assessments may change as
 * newer observations arrive; observations themselves are never modified.
 */
data class SourceHealthAssessment(
    val sourceId: Long,
    val operation: SourceOperation,
    val networkContext: NetworkContextSnapshot?,
    val status: SourceHealthStatus,
    val confidence: SourceHealthConfidence,
    val assessedAtEpochMs: Long,
    val lastObservedAtEpochMs: Long,
    val evidenceEventIds: List<String>,
    val reasonCodes: List<String>,
    val isStale: Boolean,
)

enum class SourceHealthStatus {
    HEALTHY,
    DEGRADED,
    NETWORK_RESTRICTED,
    CHALLENGE_PROTECTED,
    SOURCE_FAILURE,
    UNKNOWN,
}

enum class SourceHealthConfidence {
    LOW,
    MEDIUM,
    HIGH,
}

/**
 * Reads existing local observations and derives contextual, operation-specific health.
 *
 * This class never performs network requests and never initiates recovery actions.
 */
@Inject
class SourceHealthEvaluator(
    private val repository: SourceObservationRepository,
) {
    suspend fun assess(
        nowEpochMs: Long = System.currentTimeMillis(),
        limit: Long = DEFAULT_READ_LIMIT,
    ): List<SourceHealthAssessment> = evaluate(repository.getRecent(limit), nowEpochMs)

    /**
     * Assess only the requested sources. The repository filters before applying
     * the limit so busy unrelated sources cannot crowd out this extension's evidence.
     */
    suspend fun assessForSources(
        sourceIds: Set<Long>,
        nowEpochMs: Long = System.currentTimeMillis(),
        limit: Long = DEFAULT_READ_LIMIT,
    ): List<SourceHealthAssessment> {
        if (sourceIds.isEmpty()) return emptyList()
        return evaluate(repository.getRecentForSources(sourceIds.sorted(), limit), nowEpochMs)
    }

    /**
     * Pure evaluation entry point. Kept public so the rules can be tested without storage.
     */
    fun evaluate(
        events: List<SourceHealthEvent>,
        nowEpochMs: Long,
    ): List<SourceHealthAssessment> {
        val relevantEvents = events.filter { event ->
            event.sourceId != null && isRelevantOrigin(event)
        }

        val grouped = relevantEvents.groupBy {
            AssessmentKey(it.sourceId!!, it.operation, it.networkContext)
        }
        val networkRestrictedKeys = findNetworkRestrictedKeys(grouped, nowEpochMs)

        return grouped.map { (key, groupEvents) ->
            assessGroup(
                key = key,
                events = groupEvents,
                nowEpochMs = nowEpochMs,
                networkRestricted = key in networkRestrictedKeys,
            )
        }.sortedWith(
            compareBy<SourceHealthAssessment> { it.sourceId }
                .thenBy { it.operation.name }
                .thenBy { it.networkContext?.transport?.name.orEmpty() }
                .thenBy { it.networkContext?.isVpnActive ?: false },
        )
    }

    private fun isRelevantOrigin(event: SourceHealthEvent): Boolean {
        return when (event.operation) {
            SourceOperation.EXTENSION_LOAD,
            SourceOperation.PAGE_LIST_CACHE_READ,
            SourceOperation.PAGE_LIST_CACHE_WRITE,
            SourceOperation.IMAGE_CACHE_READ,
            SourceOperation.IMAGE_CACHE_WRITE,
            SourceOperation.IMAGE_DECODE,
            -> event.origin in LOCAL_OR_CACHE_ORIGINS

            else -> event.origin == ObservationOrigin.NETWORK || event.origin == ObservationOrigin.UNKNOWN
        }
    }

    private fun findNetworkRestrictedKeys(
        grouped: Map<AssessmentKey, List<SourceHealthEvent>>,
        nowEpochMs: Long,
    ): Set<AssessmentKey> {
        val restricted = mutableSetOf<AssessmentKey>()
        val byOperation = grouped.keys.groupBy { it.sourceId to it.operation }

        byOperation.values.forEach { keys ->
            val contexts = keys.filter { it.networkContext != null }
            for (failedKey in contexts) {
                val latestFailureContextEvent = grouped.getValue(failedKey)
                    .filter { it.origin == ObservationOrigin.NETWORK }
                    .maxByOrNull { it.occurredAtEpochMs } ?: continue
                if (
                    latestFailureContextEvent.outcome != SourceOperationOutcome.FAILURE ||
                    latestFailureContextEvent.failureClass != SourceFailureClass.HTTP_ACCESS_DENIED
                ) {
                    continue
                }

                val failedAt = latestFailureContextEvent.occurredAtEpochMs
                if (isStale(failedAt, nowEpochMs)) continue
                val successfulKeys = contexts.filter { successKey ->
                    if (successKey == failedKey) return@filter false
                    val latestSuccessContextEvent = grouped.getValue(successKey)
                        .filter { it.origin == ObservationOrigin.NETWORK }
                        .maxByOrNull { it.occurredAtEpochMs }
                    latestSuccessContextEvent != null &&
                        latestSuccessContextEvent.outcome == SourceOperationOutcome.SUCCESS &&
                        !isStale(latestSuccessContextEvent.occurredAtEpochMs, nowEpochMs) &&
                        absoluteDifference(latestSuccessContextEvent.occurredAtEpochMs, failedAt) <=
                        NETWORK_COMPARISON_WINDOW_MS
                }

                if (successfulKeys.isNotEmpty()) {
                    restricted += failedKey
                    restricted += successfulKeys
                }
            }
        }

        return restricted
    }

    private fun assessGroup(
        key: AssessmentKey,
        events: List<SourceHealthEvent>,
        nowEpochMs: Long,
        networkRestricted: Boolean,
    ): SourceHealthAssessment {
        val ordered = events.sortedByDescending { it.occurredAtEpochMs }
        val latest = ordered.first()
        val stale = isStale(latest.occurredAtEpochMs, nowEpochMs)
        val freshEvents = ordered.filter {
            (nowEpochMs - it.occurredAtEpochMs).coerceAtLeast(0L) <= STALE_AFTER_MS
        }
        val failures = freshEvents.filter { it.outcome == SourceOperationOutcome.FAILURE }
        val successes = freshEvents.filter { it.outcome == SourceOperationOutcome.SUCCESS }
        val challengeCount = failures.count { it.failureClass == SourceFailureClass.CHALLENGE_PROTECTED }
        val deterministicFailures = failures.filter {
            it.failureClass != null && it.failureClass in DETERMINISTIC_SOURCE_FAILURES
        }
        val repeatedDeterministicFailure = deterministicFailures.size >= SOURCE_FAILURE_MINIMUM &&
            successes.isEmpty() &&
            deterministicFailures.mapNotNull { it.failureClass }.distinct().size == 1

        val status = when {
            stale -> SourceHealthStatus.UNKNOWN
            challengeCount > 0 -> SourceHealthStatus.CHALLENGE_PROTECTED
            networkRestricted -> SourceHealthStatus.NETWORK_RESTRICTED
            repeatedDeterministicFailure -> SourceHealthStatus.SOURCE_FAILURE
            failures.isEmpty() && successes.isNotEmpty() -> SourceHealthStatus.HEALTHY
            failures.isNotEmpty() && successes.isNotEmpty() -> SourceHealthStatus.DEGRADED
            failures.size >= REPEATED_FAILURE_MINIMUM -> SourceHealthStatus.DEGRADED
            else -> SourceHealthStatus.UNKNOWN
        }

        val confidence = when (status) {
            SourceHealthStatus.HEALTHY -> when {
                successes.size >= 3 -> SourceHealthConfidence.HIGH
                successes.size >= 2 -> SourceHealthConfidence.MEDIUM
                else -> SourceHealthConfidence.LOW
            }
            SourceHealthStatus.SOURCE_FAILURE -> if (deterministicFailures.size >= 4) {
                SourceHealthConfidence.HIGH
            } else {
                SourceHealthConfidence.MEDIUM
            }
            SourceHealthStatus.NETWORK_RESTRICTED -> if (ordered.size >= 3) {
                SourceHealthConfidence.HIGH
            } else {
                SourceHealthConfidence.MEDIUM
            }
            SourceHealthStatus.CHALLENGE_PROTECTED -> when {
                challengeCount >= 3 -> SourceHealthConfidence.HIGH
                challengeCount >= 2 -> SourceHealthConfidence.MEDIUM
                else -> SourceHealthConfidence.LOW
            }
            SourceHealthStatus.DEGRADED -> if (ordered.size >= 2) {
                SourceHealthConfidence.MEDIUM
            } else {
                SourceHealthConfidence.LOW
            }
            SourceHealthStatus.UNKNOWN -> SourceHealthConfidence.LOW
        }.let { if (stale) SourceHealthConfidence.LOW else it }

        val reasons = buildList {
            if (stale) add(REASON_STALE)
            if (successes.isNotEmpty()) add(REASON_RECENT_SUCCESS)
            if (failures.isNotEmpty()) add(REASON_FAILURE_OBSERVED)
            if (challengeCount > 0) add(REASON_CHALLENGE_RESPONSE)
            if (networkRestricted && !stale) add(REASON_NETWORK_CONTEXT_DIFFERENCE)
            if (repeatedDeterministicFailure) add(REASON_REPEATED_OPERATION_FAILURE)
            if (failures.any { it.failureClass == SourceFailureClass.HTTP_RATE_LIMITED }) {
                add(REASON_RATE_LIMITED)
            }
            if (failures.any {
                    it.failureClass == SourceFailureClass.DNS_FAILURE ||
                        it.failureClass == SourceFailureClass.CONNECTION_FAILURE ||
                        it.failureClass == SourceFailureClass.TIMEOUT ||
                        it.failureClass == SourceFailureClass.CONNECTION_INTERRUPTED
                }
            ) {
                add(REASON_NETWORK_ERROR)
            }
            if (successes.isEmpty() && failures.isEmpty()) add(REASON_INSUFFICIENT_EVIDENCE)
        }

        return SourceHealthAssessment(
            sourceId = key.sourceId,
            operation = key.operation,
            networkContext = key.networkContext,
            status = status,
            confidence = confidence,
            assessedAtEpochMs = nowEpochMs,
            lastObservedAtEpochMs = latest.occurredAtEpochMs,
            evidenceEventIds = freshEvents.take(MAX_EVIDENCE_EVENT_IDS).map { it.eventId },
            reasonCodes = reasons,
            isStale = stale,
        )
    }

    private fun isStale(occurredAtEpochMs: Long, nowEpochMs: Long): Boolean =
        (nowEpochMs - occurredAtEpochMs).coerceAtLeast(0L) > STALE_AFTER_MS

    private data class AssessmentKey(
        val sourceId: Long,
        val operation: SourceOperation,
        val networkContext: NetworkContextSnapshot?,
    )

    private companion object {
        const val DEFAULT_READ_LIMIT = 1_000L
        const val MAX_EVIDENCE_EVENT_IDS = 20
        const val STALE_AFTER_MS = 24L * 60 * 60 * 1_000
        const val NETWORK_COMPARISON_WINDOW_MS = STALE_AFTER_MS
        const val REPEATED_FAILURE_MINIMUM = 2
        const val SOURCE_FAILURE_MINIMUM = 3

        const val REASON_STALE = "OBSERVATION_STALE"
        const val REASON_RECENT_SUCCESS = "SUCCESS_OBSERVED"
        const val REASON_FAILURE_OBSERVED = "FAILURE_OBSERVED"
        const val REASON_CHALLENGE_RESPONSE = "CHALLENGE_RESPONSE_OBSERVED"
        const val REASON_NETWORK_CONTEXT_DIFFERENCE = "NETWORK_CONTEXT_DIFFERENCE"
        const val REASON_REPEATED_OPERATION_FAILURE = "REPEATED_OPERATION_FAILURE"
        const val REASON_RATE_LIMITED = "RATE_LIMITED"
        const val REASON_NETWORK_ERROR = "NETWORK_ERROR"
        const val REASON_INSUFFICIENT_EVIDENCE = "INSUFFICIENT_EVIDENCE"

        val LOCAL_OR_CACHE_ORIGINS = setOf(
            ObservationOrigin.LOCAL,
            ObservationOrigin.CACHE,
            ObservationOrigin.UNKNOWN,
        )
        val DETERMINISTIC_SOURCE_FAILURES = setOf(
            SourceFailureClass.PARSE_FAILURE,
            SourceFailureClass.EXTENSION_FAILURE,
            SourceFailureClass.REPOSITORY_FAILURE,
        )

        fun absoluteDifference(first: Long, second: Long): Long =
            if (first >= second) first - second else second - first
    }
}
