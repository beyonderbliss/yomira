package tachiyomi.data.homefeedback

import app.cash.sqldelight.async.coroutines.awaitAsList
import app.cash.sqldelight.async.coroutines.awaitAsOne
import app.cash.sqldelight.async.coroutines.awaitAsOneOrNull
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import tachiyomi.data.Database
import tachiyomi.domain.homefeedback.model.HomeFeedback
import tachiyomi.domain.homefeedback.model.HomeFeedbackLifecycleResult
import tachiyomi.domain.homefeedback.model.HomeFeedbackPreference
import tachiyomi.domain.homefeedback.model.HomeFeedbackSourceKind
import tachiyomi.domain.homefeedback.model.HomeFeedbackWriteResult
import tachiyomi.domain.homefeedback.repository.HomeFeedbackRepository
import tachiyomi.domain.source.service.HomeFeedbackIncognitoPolicy
import tachiyomi.domain.source.service.HomeFeedbackSourceIdentity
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

    override suspend fun deleteOrphan(
        feedbackId: String,
        expectedSourceId: Long,
        expectedRemoteUrl: String,
    ): HomeFeedbackLifecycleResult {
        require(feedbackId.isNotBlank()) { "feedbackId must not be blank" }
        require(expectedRemoteUrl.isNotBlank()) { "expectedRemoteUrl must not be blank" }

        return incognitoWriteCoordinator.withLock {
            database.transactionWithResult {
                val feedback = database.home_feedbackQueries
                    .getFeedbackById(feedbackId, ::mapHomeFeedback)
                    .awaitAsOneOrNull()
                    ?: return@transactionWithResult HomeFeedbackLifecycleResult.NotFound

                if (
                    feedback.sourceId != expectedSourceId ||
                    feedback.remoteUrl != expectedRemoteUrl
                ) {
                    return@transactionWithResult HomeFeedbackLifecycleResult.StaleRecord
                }

                if (!feedback.isOrphaned) {
                    return@transactionWithResult HomeFeedbackLifecycleResult.NotOrphaned
                }

                database.home_feedbackQueries.deleteFeedbackById(feedbackId)
                HomeFeedbackLifecycleResult.Deleted
            }
        }
    }

    override suspend fun rebind(
        feedbackId: String,
        expectedSourceId: Long,
        expectedRemoteUrl: String,
        targetSourceId: Long,
        targetRemoteUrl: String,
        nowEpochMs: Long,
        confirmed: Boolean,
    ): HomeFeedbackLifecycleResult {
        if (!confirmed) return HomeFeedbackLifecycleResult.ConfirmationRequired
        require(feedbackId.isNotBlank()) { "feedbackId must not be blank" }
        require(expectedRemoteUrl.isNotBlank()) { "expectedRemoteUrl must not be blank" }
        require(targetRemoteUrl.isNotBlank()) { "targetRemoteUrl must not be blank" }
        require(nowEpochMs >= 0) { "nowEpochMs must not be negative" }

        return incognitoPolicy.withIdentity(targetSourceId) { targetIdentity ->
            incognitoWriteCoordinator.withLock<HomeFeedbackLifecycleResult> {
                if (incognitoPolicy.isIncognito(targetIdentity)) {
                    return@withLock HomeFeedbackLifecycleResult.IncognitoBlocked
                }

                database.transactionWithResult {
                    val feedback = database.home_feedbackQueries
                        .getFeedbackById(feedbackId, ::mapHomeFeedback)
                        .awaitAsOneOrNull()
                        ?: return@transactionWithResult HomeFeedbackLifecycleResult.NotFound

                    if (
                        feedback.sourceId != expectedSourceId ||
                        feedback.remoteUrl != expectedRemoteUrl
                    ) {
                        return@transactionWithResult HomeFeedbackLifecycleResult.StaleRecord
                    }

                    if (!feedback.isOrphaned) {
                        return@transactionWithResult HomeFeedbackLifecycleResult.NotOrphaned
                    }

                    val oldIdentity = when (feedback.sourceKind) {
                        HomeFeedbackSourceKind.LOCAL -> HomeFeedbackSourceIdentity.Local
                        HomeFeedbackSourceKind.EXTENSION -> feedback.sourcePackageName?.let {
                            HomeFeedbackSourceIdentity.Extension(feedback.sourceId, it)
                        } ?: HomeFeedbackSourceIdentity.Unknown
                    }
                    if (incognitoPolicy.isIncognito(oldIdentity)) {
                        return@transactionWithResult HomeFeedbackLifecycleResult.IncognitoBlocked
                    }

                    database.home_feedbackQueries
                        .getMangaIdBySourceEntry(targetSourceId, targetRemoteUrl)
                        .awaitAsOneOrNull()
                        ?: return@transactionWithResult HomeFeedbackLifecycleResult.TargetMissing

                    val existingTarget = database.home_feedbackQueries
                        .getFeedbackBySourceEntry(targetSourceId, targetRemoteUrl, ::mapHomeFeedback)
                        .awaitAsOneOrNull()
                    if (existingTarget != null && existingTarget.feedbackId != feedbackId) {
                        return@transactionWithResult HomeFeedbackLifecycleResult.TargetAlreadyBound
                    }

                    val updatedAtEpochMs = maxOf(nowEpochMs, feedback.updatedAtEpochMs + 1)
                    database.home_feedbackQueries.updateFeedbackBinding(
                        sourceId = targetSourceId,
                        remoteUrl = targetRemoteUrl,
                        sourceKind = targetIdentity.toStorageValue(),
                        sourcePackageName = targetIdentity.packageNameOrNull(),
                        reboundAtEpochMs = updatedAtEpochMs,
                        updatedAtEpochMs = updatedAtEpochMs,
                        feedbackId = feedbackId,
                    )
                    HomeFeedbackLifecycleResult.Rebound
                }
            }
        }
    }

    override suspend fun clearAll(confirmed: Boolean): HomeFeedbackLifecycleResult {
        if (!confirmed) return HomeFeedbackLifecycleResult.ConfirmationRequired

        return incognitoWriteCoordinator.withLock {
            database.transactionWithResult {
                val recordCount = database.home_feedbackQueries.getFeedbackCount().awaitAsOne()
                if (recordCount == 0L) {
                    return@transactionWithResult HomeFeedbackLifecycleResult.NoChange
                }

                database.home_feedbackQueries.deleteAllFeedback()
                HomeFeedbackLifecycleResult.Cleared(recordCount)
            }
        }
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

        return incognitoPolicy.withIdentity(sourceId) { sourceIdentity ->
            incognitoWriteCoordinator.withLock<HomeFeedbackWriteResult> {
                if (incognitoPolicy.isIncognito(sourceIdentity)) {
                    return@withLock HomeFeedbackWriteResult.IncognitoBlocked
                }

                database.transactionWithResult {
                    database.home_feedbackQueries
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
                            sourceKind = sourceIdentity.toStorageValue(),
                            sourcePackageName = sourceIdentity.packageNameOrNull(),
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

                    HomeFeedbackWriteResult.Saved
                }
            }
        }
    }

    private fun HomeFeedbackSourceIdentity.toStorageValue(): String = when (this) {
        HomeFeedbackSourceIdentity.Local -> "local"
        is HomeFeedbackSourceIdentity.Extension -> "extension"
        HomeFeedbackSourceIdentity.Unknown -> error("Unknown source identity cannot be persisted")
    }

    private fun HomeFeedbackSourceIdentity.packageNameOrNull(): String? =
        (this as? HomeFeedbackSourceIdentity.Extension)?.packageName

    private fun HomeFeedbackPreference.toStorageValue(): String = when (this) {
        HomeFeedbackPreference.NEUTRAL -> "neutral"
        HomeFeedbackPreference.MORE_LIKE_THIS -> "more_like_this"
        HomeFeedbackPreference.NOT_INTERESTED -> "not_interested"
    }

    private fun mapHomeFeedback(
        feedbackId: String,
        identityNamespace: String,
        sourceKind: String,
        sourcePackageName: String?,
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
        sourceKind = when (sourceKind) {
            "local" -> HomeFeedbackSourceKind.LOCAL
            "extension" -> HomeFeedbackSourceKind.EXTENSION
            else -> error("Unknown Home feedback source kind: $sourceKind")
        },
        sourcePackageName = sourcePackageName,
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
