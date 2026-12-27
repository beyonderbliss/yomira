package tachiyomi.domain.homefeedback.repository

import tachiyomi.domain.homefeedback.model.HomeFeedback
import tachiyomi.domain.homefeedback.model.HomeFeedbackPreference
import tachiyomi.domain.homefeedback.model.HomeFeedbackWriteResult

/**
 * Local-only, source-entry-scoped feedback storage.
 *
 * Implementations must serialize writes with Incognito preference mutations,
 * reject unresolved/Incognito sources, and retain records independently of
 * the lifetime of their local manga rows.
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
}
