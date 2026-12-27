package tachiyomi.data.homefeedback

import app.cash.sqldelight.async.coroutines.awaitAsList
import app.cash.sqldelight.async.coroutines.awaitAsOneOrNull
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import tachiyomi.data.Database
import tachiyomi.domain.homefeedback.model.HomeFeedback
import tachiyomi.domain.homefeedback.model.HomeFeedbackPreference
import tachiyomi.domain.homefeedback.model.HomeFeedbackWriteResult
import tachiyomi.domain.homefeedback.repository.HomeFeedbackRepository
import tachiyomi.domain.source.service.HomeFeedbackIncognitoPolicy
import tachiyomi.domain.source.service.IncognitoWriteCoordinator
import java.util.UUID

@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
class HomeFeedbackRepositoryImpl(
    private val database: Database,
    private val incognitoWriteCoordinator: IncognitoWriteCoordinator,
    private val incognitoPolicy: HomeFeedbackIncognitoPolicy,
) : HomeFeedbackRepository {

    override suspend fun getAll(): List<HomeFeedback> {
        return database.home_feedbackQueries
            .getAllFeedback(::mapHomeFeedback)
            .awaitAsList()
    }

    override suspend fun getBySourceEntry(sourceId: Long, remoteUrl: String): HomeFeedback? {
        return database.home_feedbackQueries
            .getFeedbackBySourceEntry(sourceId, remoteUrl, ::mapHomeFeedback)
            .awaitAsOneOrNull()
    }

    override suspend fun setPreference(
        sourceId: Long,
        remoteUrl: String,
        preference: HomeFeedbackPreference,
        nowEpochMs: Long,
    ): HomeFeedbackWriteResult {
        return mutate(
            sourceId = sourceId,
            remoteUrl = remoteUrl,
            nowEpochMs = nowEpochMs,
            preference = preference,
        )
    }

    override suspend fun setAlreadyRead(
        sourceId: Long,
        remoteUrl: String,
        alreadyRead: Boolean,
        nowEpochMs: Long,
    ): HomeFeedbackWriteResult {
        return mutate(
            sourceId = sourceId,
            remoteUrl = remoteUrl,
            nowEpochMs = nowEpochMs,
            alreadyRead = alreadyRead,
        )
    }

    override suspend fun setHidden(
        sourceId: Long,
        remoteUrl: String,
        hidden: Boolean,
        nowEpochMs: Long,
    ): HomeFeedbackWriteResult {
        return mutate(
            sourceId = sourceId,
            remoteUrl = remoteUrl,
            nowEpochMs = nowEpochMs,
            hidden = hidden,
        )
    }

    private suspend fun mutate(
        sourceId: Long,
        remoteUrl: String,
        nowEpochMs: Long,
        preference: HomeFeedbackPreference? = null,
        alreadyRead: Boolean? = null,
        hidden: Boolean? = null,
    ): HomeFeedbackWriteResult {
        require(remoteUrl.isNotBlank()) { "remoteUrl must not be blank" }
        require(nowEpochMs >= 0) { "nowEpochMs must not be negative" }

        // Resolve before locking so extension initialization cannot hold the
        // preference/feedback serialization boundary while it is unavailable.
        val sourceIdentity = incognitoPolicy.resolve(sourceId)

        return incognitoWriteCoordinator.withLock {
            if (incognitoPolicy.isIncognito(sourceIdentity)) {
                return@withLock HomeFeedbackWriteResult.IncognitoBlocked
            }

            database.transactionWithResult {
                val attachedMangaId = database.home_feedbackQueries
                    .getMangaIdBySourceEntry(sourceId, remoteUrl)
                    .awaitAsOneOrNull()
                    ?: return@transactionWithResult HomeFeedbackWriteResult.SourceEntryMissing

                val current = database.home_feedbackQueries
                    .getFeedbackBySourceEntry(sourceId, remoteUrl, ::mapHomeFeedback)
                    .awaitAsOneOrNull()

                if (current == null) {
                    val nextPreference = preference ?: HomeFeedbackPreference.NEUTRAL
                    val nextAlreadyRead = alreadyRead ?: false
                    val nextHidden = hidden ?: false

                    if (
                        nextPreference == HomeFeedbackPreference.NEUTRAL &&
                        !nextAlreadyRead &&
                        !nextHidden
                    ) {
                        return@transactionWithResult HomeFeedbackWriteResult.NoChange
                    }

                    database.home_feedbackQueries.insertFeedback(
                        feedbackId = UUID.randomUUID().toString(),
                        identityNamespace = IDENTITY_NAMESPACE,
                        sourceId = sourceId,
                        remoteUrl = remoteUrl,
                        preferenceStance = nextPreference.toStorageValue(),
                        alreadyRead = nextAlreadyRead,
                        hidden = nextHidden,
                        createdAtEpochMs = nowEpochMs,
                        updatedAtEpochMs = nowEpochMs,
                    )
                    return@transactionWithResult HomeFeedbackWriteResult.Saved
                }

                val nextPreference = preference ?: current.preference
                val nextAlreadyRead = alreadyRead ?: current.alreadyRead
                val nextHidden = hidden ?: current.hidden

                if (
                    nextPreference == current.preference &&
                    nextAlreadyRead == current.alreadyRead &&
                    nextHidden == current.hidden
                ) {
                    return@transactionWithResult HomeFeedbackWriteResult.NoChange
                }

                val updatedAtEpochMs = maxOf(nowEpochMs, current.updatedAtEpochMs + 1)

                if (preference != null) {
                    database.home_feedbackQueries.updatePreference(
                        preferenceStance = preference.toStorageValue(),
                        updatedAtEpochMs = updatedAtEpochMs,
                        feedbackId = current.feedbackId,
                    )
                }
                if (alreadyRead != null) {
                    database.home_feedbackQueries.updateAlreadyRead(
                        alreadyRead = alreadyRead,
                        updatedAtEpochMs = updatedAtEpochMs,
                        feedbackId = current.feedbackId,
                    )
                }
                if (hidden != null) {
                    database.home_feedbackQueries.updateHidden(
                        hidden = hidden,
                        updatedAtEpochMs = updatedAtEpochMs,
                        feedbackId = current.feedbackId,
                    )
                }

                // Keep the exact manga row lookup inside the transaction. The
                // value is intentionally not persisted as feedback identity.
                check(attachedMangaId == current.attachedMangaId)
                HomeFeedbackWriteResult.Saved
            }
        }
    }

    private fun HomeFeedbackPreference.toStorageValue(): String = when (this) {
        HomeFeedbackPreference.NEUTRAL -> "neutral"
        HomeFeedbackPreference.MORE_LIKE_THIS -> "more_like_this"
        HomeFeedbackPreference.NOT_INTERESTED -> "not_interested"
    }

    private fun mapHomeFeedback(
        feedbackId: String,
        identityNamespace: String,
        sourceId: Long,
        remoteUrl: String,
        preferenceStance: String,
        alreadyRead: Boolean,
        hidden: Boolean,
        createdAtEpochMs: Long,
        updatedAtEpochMs: Long,
        reboundAtEpochMs: Long?,
        attachedMangaId: Long?,
    ): HomeFeedback = HomeFeedback(
        feedbackId = feedbackId,
        identityNamespace = identityNamespace,
        sourceId = sourceId,
        remoteUrl = remoteUrl,
        preference = when (preferenceStance) {
            "neutral" -> HomeFeedbackPreference.NEUTRAL
            "more_like_this" -> HomeFeedbackPreference.MORE_LIKE_THIS
            "not_interested" -> HomeFeedbackPreference.NOT_INTERESTED
            else -> error("Unknown Home feedback preference: $preferenceStance")
        },
        alreadyRead = alreadyRead,
        hidden = hidden,
        createdAtEpochMs = createdAtEpochMs,
        updatedAtEpochMs = updatedAtEpochMs,
        reboundAtEpochMs = reboundAtEpochMs,
        attachedMangaId = attachedMangaId,
    )

    private companion object {
        const val IDENTITY_NAMESPACE = "mihon-source-entry/v1"
    }
}
