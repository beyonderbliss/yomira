package tachiyomi.domain.source.service

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.sync.Mutex

/**
 * Serializes Incognito preference mutations with Home feedback persistence.
 * The suspending block can include a complete feedback database transaction.
 */
@Inject
@SingleIn(AppScope::class)
class IncognitoWriteCoordinator {
    private val mutex = Mutex()

    suspend fun <T> withLock(block: suspend () -> T): T {
        mutex.lock()
        return try {
            block()
        } finally {
            mutex.unlock()
        }
    }
}
