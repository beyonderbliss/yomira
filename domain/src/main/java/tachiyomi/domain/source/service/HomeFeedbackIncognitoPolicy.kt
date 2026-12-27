package tachiyomi.domain.source.service

/** Source identity captured before entering [IncognitoWriteCoordinator]. */
sealed interface HomeFeedbackSourceIdentity {
    data object Unknown : HomeFeedbackSourceIdentity
    data object Local : HomeFeedbackSourceIdentity
    data class Extension(val sourceId: Long, val packageName: String) : HomeFeedbackSourceIdentity
}

/**
 * Feedback-only policy; it does not replace Mihon's GetIncognitoState behavior.
 * Resolve before acquiring the coordinator. Evaluate isIncognito only while
 * holding it, and retain the lock through feedback SQL commit or rollback.
 */
interface HomeFeedbackIncognitoPolicy {
    suspend fun resolve(sourceId: Long?): HomeFeedbackSourceIdentity
    fun isIncognito(identity: HomeFeedbackSourceIdentity): Boolean
}
