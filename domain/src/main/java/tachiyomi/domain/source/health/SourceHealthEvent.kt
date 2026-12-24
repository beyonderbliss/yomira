package tachiyomi.domain.source.health

/**
 * Immutable record of one source-related operation.
 *
 * IDs are supplied by the observation layer. A correlation ID groups events
 * from one logical flow; every individual event receives its own event ID.
 * Timestamps use Unix epoch milliseconds.
 *
 * Do not add request/response bodies, cookies, authorization data, or private
 * full URLs to this model.
 */
data class SourceHealthEvent(
    val eventId: String,
    val correlationId: String,

    val sourceId: Long?,
    val extensionId: String?,

    val operation: SourceOperation,
    val occurredAtEpochMs: Long,
    val durationMs: Long?,

    val outcome: SourceOperationOutcome,
    val failureClass: SourceFailureClass?,

    val httpStatusCode: Int?,
    val exceptionType: String?,

    val networkContext: NetworkContextSnapshot?,
    val cacheContext: CacheContext?,

    val attemptNumber: Int,
    val origin: ObservationOrigin,
) {
    init {
        require(eventId.isNotBlank()) { "eventId must not be blank" }
        require(correlationId.isNotBlank()) { "correlationId must not be blank" }
        require(durationMs == null || durationMs >= 0) { "durationMs must not be negative" }
        require(httpStatusCode == null || httpStatusCode in 100..599) {
            "httpStatusCode must be a valid HTTP status code"
        }
        require(attemptNumber >= 1) { "attemptNumber must be at least 1" }
        require(
            (outcome == SourceOperationOutcome.FAILURE) == (failureClass != null),
        ) {
            "failureClass must be present only when outcome is FAILURE"
        }
    }
}
