package eu.kanade.domain.source.interactor

import dev.zacsweers.metro.Inject
import eu.kanade.domain.source.service.SourcePreferences
import tachiyomi.core.common.preference.getAndSet
import tachiyomi.domain.source.service.IncognitoWriteCoordinator

@Inject
class ToggleIncognito(
    private val preferences: SourcePreferences,
    private val coordinator: IncognitoWriteCoordinator,
) {
    suspend fun await(extensions: String, enable: Boolean) {
        coordinator.withLock {
            preferences.incognitoExtensions.getAndSet {
                if (enable) it.plus(extensions) else it.minus(extensions)
            }
        }
    }
}
