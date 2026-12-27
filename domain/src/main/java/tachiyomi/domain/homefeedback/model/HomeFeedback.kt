package tachiyomi.domain.homefeedback.model

enum class HomeFeedbackPreference {
    NEUTRAL,
    MORE_LIKE_THIS,
    NOT_INTERESTED,
}

enum class HomeFeedbackSourceKind {
    LOCAL,
    EXTENSION,
}

data class HomeFeedback(
    val feedbackId: String,
    val identityNamespace: String,
    val sourceKind: HomeFeedbackSourceKind,
    /**
     * Captured extension package for Incognito policy; null for LocalSource.
     * This is policy context only and is never part of the source-entry matching key.
     */
    val sourcePackageName: String?,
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


/**
 * Results for explicit Home feedback data-management actions.
 *
 * These actions do not create preference evidence. They are serialized with
 * feedback writes, but remain available while Incognito is active.
 */
sealed interface HomeFeedbackLifecycleResult {
    data object Deleted : HomeFeedbackLifecycleResult
    data object Rebound : HomeFeedbackLifecycleResult
    data object TargetMissing : HomeFeedbackLifecycleResult
    data object TargetAlreadyBound : HomeFeedbackLifecycleResult
    data object IncognitoBlocked : HomeFeedbackLifecycleResult
    data class Cleared(val recordCount: Long) : HomeFeedbackLifecycleResult
    data object NoChange : HomeFeedbackLifecycleResult
    data object NotFound : HomeFeedbackLifecycleResult
    data object StaleRecord : HomeFeedbackLifecycleResult
    data object NotOrphaned : HomeFeedbackLifecycleResult
    data object ConfirmationRequired : HomeFeedbackLifecycleResult
}
