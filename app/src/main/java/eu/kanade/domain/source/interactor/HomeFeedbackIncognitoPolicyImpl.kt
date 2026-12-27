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

/** Resolves source identity from the loaded extension map for Home feedback. */
@Inject
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
class HomeFeedbackIncognitoPolicyImpl(
    private val basePreferences: BasePreferences,
    private val sourcePreferences: SourcePreferences,
    private val extensionManager: ExtensionManager,
) : HomeFeedbackIncognitoPolicy {

    override suspend fun resolve(sourceId: Long?): HomeFeedbackSourceIdentity {
        if (sourceId == null) return HomeFeedbackSourceIdentity.Unknown
        if (sourceId == LocalSource.ID) return HomeFeedbackSourceIdentity.Local
        val packageName = extensionManager.getExtensionPackage(sourceId)
            ?: return HomeFeedbackSourceIdentity.Unknown
        return HomeFeedbackSourceIdentity.Extension(sourceId, packageName)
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
