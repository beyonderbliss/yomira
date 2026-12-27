package eu.kanade.tachiyomi.data.backup.create.creators

import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.Preference
import tachiyomi.core.common.preference.PreferenceStore
import tachiyomi.domain.source.service.SourceManager

class PreferenceBackupCreatorIncognitoTest {

    @Test
    fun `app-state global Incognito key stays excluded while extension set remains backed up`() {
        val preferenceStore = mockk<PreferenceStore> {
            every { getAll() } returns mapOf(
                Preference.appStateKey("incognito_mode") to false,
                "incognito_extensions" to setOf("org.example.reader"),
            )
        }
        val creator = PreferenceBackupCreator(mockk<SourceManager>(relaxed = true), preferenceStore)

        creator.createApp(includePrivatePreferences = false).map { it.key } shouldBe
            listOf("incognito_extensions")
    }
}
