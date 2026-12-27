package eu.kanade.tachiyomi.data.backup.restore.restorers

import android.content.Context
import eu.kanade.tachiyomi.data.backup.models.BackupPreference
import eu.kanade.tachiyomi.data.backup.models.StringSetPreferenceValue
import io.mockk.Runs
import io.mockk.any
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.domain.category.interactor.GetCategories
import tachiyomi.domain.source.service.IncognitoWriteCoordinator

@OptIn(ExperimentalCoroutinesApi::class)
class PreferenceRestorerIncognitoTest {

    @Test
    fun `app preference restore waits for the shared Incognito coordinator`() = runTest {
        val preferenceStore = mockk<PreferenceStore>()
        val incognitoExtensions = mockk<Preference<Set<String>>>(relaxed = true)
        every { preferenceStore.getAll() } returns mapOf("incognito_extensions" to emptySet<String>())
        every { preferenceStore.getStringSet("incognito_extensions", any()) } returns incognitoExtensions
        every { incognitoExtensions.set(any()) } just Runs

        val coordinator = IncognitoWriteCoordinator()
        val restorer = PreferenceRestorer(
            mockk<Context>(relaxed = true),
            mockk<GetCategories>(relaxed = true),
            preferenceStore,
            coordinator,
        )
        val preferences = listOf(
            BackupPreference("incognito_extensions", StringSetPreferenceValue(setOf("org.example.reader"))),
        )

        val restoreJob = coordinator.withLock {
            val job = launch { restorer.restoreAppPreferences(preferences, backupCategories = null) }
            runCurrent()
            verify(exactly = 0) { incognitoExtensions.set(any()) }
            job
        }

        restoreJob.join()
        verify(exactly = 1) { incognitoExtensions.set(setOf("org.example.reader")) }
    }
}
