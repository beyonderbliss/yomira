package tachiyomi.domain.source.health

/**
 * A normalized description of an observed failure.
 *
 * A failure class records evidence; it does not by itself conclude that the
 * source is unhealthy.
 */
enum class SourceFailureClass {
    DNS_FAILURE,
    CONNECTION_FAILURE,
    TIMEOUT,
    CONNECTION_INTERRUPTED,

    HTTP_ACCESS_DENIED,
    HTTP_RATE_LIMITED,
    CHALLENGE_PROTECTED,
    RESOURCE_NOT_FOUND,

    EMPTY_RESULT,
    PARSE_FAILURE,
    INVALID_IMAGE_RESPONSE,
    IMAGE_DECODE_FAILURE,

    CACHE_FAILURE,
    EXTENSION_FAILURE,
    REPOSITORY_FAILURE,
    UNKNOWN_FAILURE,
}
