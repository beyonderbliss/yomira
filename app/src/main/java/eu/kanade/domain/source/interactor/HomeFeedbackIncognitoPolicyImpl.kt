package eu.kanade.domain.source.interactor

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.domain.base.BasePreferences
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.tachiyomi.extension.ExtensionManager
import tachiyomi.domain.source.service.HomeFeedbackIncognitoPolicy
import tachiyomi.domain.source.service.HomeFeedbackSourceIdentity
import tachiyomi.source.local.LocalSource

/** Holds a stable loaded-source identity while Home feedback is checked and persisted. */
@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
class HomeFeedbackIncognitoPolicyImpl(
    private val basePreferences: BasePreferences,
    private val sourcePreferences: SourcePreferences,
    private val extensionManager: ExtensionManager,
) : HomeFeedbackIncognitoPolicy {

    override suspend fun <T> withIdentity(
        sourceId: Long?,
        block: suspend (HomeFeedbackSourceIdentity) -> T,
    ): T {
        if (sourceId == null) return block(HomeFeedbackSourceIdentity.Unknown)
        if (sourceId == LocalSource.ID) return block(HomeFeedbackSourceIdentity.Local)

        return extensionManager.withExtensionPackageForSource(sourceId) { packageName ->
            val identity = packageName?.let {
                HomeFeedbackSourceIdentity.Extension(sourceId, it)
            } ?: HomeFeedbackSourceIdentity.Unknown
            block(identity)
        }
    }

    /** Must be evaluated while holding IncognitoWriteCoordinator. */
    override fun isIncognito(identity: HomeFeedbackSourceIdentity): Boolean {
        if (basePreferences.incognitoMode.get()) return true
        return when (identity) {
            HomeFeedbackSourceIdentity.Unknown -> true
            HomeFeedbackSourceIdentity.Local -> false
            is HomeFeedbackSourceIdentity.Extension ->
                identity.packageName in sourcePreferences.incognitoExtensions.get()
        }
    }
}
