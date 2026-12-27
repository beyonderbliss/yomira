package eu.kanade.domain.source.interactor

import eu.kanade.domain.base.BasePreferences
import eu.kanade.domain.source.service.SourcePreferences
import eu.kanade.tachiyomi.extension.ExtensionManager
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Test
import tachiyomi.core.common.preference.Preference
import tachiyomi.domain.source.service.HomeFeedbackSourceIdentity

class HomeFeedbackIncognitoPolicyImplTest {

    private val globalPreference = mockk<Preference<Boolean>>()
    private val extensionPreference = mockk<Preference<Set<String>>>()
    private val basePreferences = mockk<BasePreferences> {
        every { incognitoMode } returns globalPreference
    }
    private val sourcePreferences = mockk<SourcePreferences> {
        every { incognitoExtensions } returns extensionPreference
    }
    private val extensionManager = mockk<ExtensionManager>()
    private val policy = HomeFeedbackIncognitoPolicyImpl(basePreferences, sourcePreferences, extensionManager)

    @Test
    fun `unknown and unloaded sources fail closed`() = kotlinx.coroutines.test.runTest {
        every { globalPreference.get() } returns false
        val unknown = policy.withIdentity(null) { it }
        unknown shouldBe HomeFeedbackSourceIdentity.Unknown
        policy.isIncognito(unknown) shouldBe true

        coEvery {
            extensionManager.withExtensionPackageForSource<HomeFeedbackSourceIdentity>(42L, any())
        } coAnswers {
            secondArg<suspend (String?) -> HomeFeedbackSourceIdentity>().invoke(null)
        }
        val unloaded = policy.withIdentity(42L) { it }
        unloaded shouldBe HomeFeedbackSourceIdentity.Unknown
        policy.isIncognito(unloaded) shouldBe true
    }

    @Test
    fun `local source follows only global Incognito preference`() = kotlinx.coroutines.test.runTest {
        every { globalPreference.get() } returns false
        val local = policy.withIdentity(0L) { it }
        local shouldBe HomeFeedbackSourceIdentity.Local
        policy.isIncognito(local) shouldBe false
        every { globalPreference.get() } returns true
        policy.isIncognito(local) shouldBe true
    }

    @Test
    fun `extension source checks global and captured package membership`() = kotlinx.coroutines.test.runTest {
        every { globalPreference.get() } returns false
        every { extensionPreference.get() } returns setOf("org.example.reader")
        coEvery {
            extensionManager.withExtensionPackageForSource<HomeFeedbackSourceIdentity>(42L, any())
        } coAnswers {
            secondArg<suspend (String?) -> HomeFeedbackSourceIdentity>().invoke("org.example.reader")
        }

        val extension = policy.withIdentity(42L) { it }
        extension shouldBe HomeFeedbackSourceIdentity.Extension(42L, "org.example.reader")
        policy.isIncognito(extension) shouldBe true

        policy.isIncognito(extension) shouldBe true

        every { extensionPreference.get() } returns emptySet()
        policy.isIncognito(extension) shouldBe false
        every { globalPreference.get() } returns true
        policy.isIncognito(extension) shouldBe true
    }
}
