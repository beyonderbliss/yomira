package tachiyomi.domain.homefeedback.model

enum class HomeFeedbackPreference {
    NEUTRAL,
    MORE_LIKE_THIS,
    NOT_INTERESTED,
}

data class HomeFeedback(
    val feedbackId: String,
    val identityNamespace: String,
    val sourceId: Long,
    val remoteUrl: String,
    val preference: HomeFeedbackPreference,
    val alreadyRead: Boolean,
    val hidden: Boolean,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val reboundAtEpochMs: Long?,
    /** Current local manga row ID, derived by exact source-entry lookup; never persisted as identity. */
    val attachedMangaId: Long?,
) {
    val isOrphaned: Boolean
        get() = attachedMangaId == null
}

sealed interface HomeFeedbackWriteResult {
    data object Saved : HomeFeedbackWriteResult
    data object NoChange : HomeFeedbackWriteResult
    data object IncognitoBlocked : HomeFeedbackWriteResult
    data object SourceEntryMissing : HomeFeedbackWriteResult
}
