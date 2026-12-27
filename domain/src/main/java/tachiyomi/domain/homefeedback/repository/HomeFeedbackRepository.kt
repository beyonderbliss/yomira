package tachiyomi.domain.homefeedback.repository

import tachiyomi.domain.homefeedback.model.HomeFeedback
import tachiyomi.domain.homefeedback.model.HomeFeedbackLifecycleResult
import tachiyomi.domain.homefeedback.model.HomeFeedbackPreference
import tachiyomi.domain.homefeedback.model.HomeFeedbackWriteResult

/**
 * Local-only, source-entry-scoped feedback storage.
 *
 * Implementations must serialize preference-evidence writes with Incognito
 * preference mutations, reject unresolved/Incognito identities for create/update
 * and rebind, and retain records independently of local manga-row lifetime.
 * Explicit deletion and Clear All are data-management actions, not preference
 * evidence, and remain available while Incognito is active.
 */
interface HomeFeedbackRepository {
    suspend fun getAll(): List<HomeFeedback>

    suspend fun getBySourceEntry(sourceId: Long, remoteUrl: String): HomeFeedback?

    suspend fun setPreference(
        sourceId: Long,
        remoteUrl: String,
        preference: HomeFeedbackPreference,
        nowEpochMs: Long,
    ): HomeFeedbackWriteResult

    suspend fun setAlreadyRead(
        sourceId: Long,
        remoteUrl: String,
        alreadyRead: Boolean,
        nowEpochMs: Long,
    ): HomeFeedbackWriteResult

    suspend fun setHidden(
        sourceId: Long,
        remoteUrl: String,
        hidden: Boolean,
        nowEpochMs: Long,
    ): HomeFeedbackWriteResult

    /** Deletes one record only when its exact source-entry pair is currently orphaned. */
    suspend fun deleteOrphan(
        feedbackId: String,
        expectedSourceId: Long,
        expectedRemoteUrl: String,
    ): HomeFeedbackLifecycleResult

    /** Rebinds an orphan to an existing entry only after explicit user confirmation. */
    suspend fun rebind(
        feedbackId: String,
        expectedSourceId: Long,
        expectedRemoteUrl: String,
        targetSourceId: Long,
        targetRemoteUrl: String,
        nowEpochMs: Long,
        confirmed: Boolean,
    ): HomeFeedbackLifecycleResult

    /** Must be called only after the user has explicitly confirmed the destructive action. */
    suspend fun clearAll(confirmed: Boolean): HomeFeedbackLifecycleResult
}
