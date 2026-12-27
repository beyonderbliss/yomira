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
        policy.resolve(null) shouldBe HomeFeedbackSourceIdentity.Unknown
        policy.isIncognito(HomeFeedbackSourceIdentity.Unknown) shouldBe true

        coEvery { extensionManager.getExtensionPackage(42L) } returns null
        val unloaded = policy.resolve(42L)
        unloaded shouldBe HomeFeedbackSourceIdentity.Unknown
        policy.isIncognito(unloaded) shouldBe true
    }

    @Test
    fun `local source follows only global Incognito preference`() = kotlinx.coroutines.test.runTest {
        every { globalPreference.get() } returns false
        val local = policy.resolve(0L)
        local shouldBe HomeFeedbackSourceIdentity.Local
        policy.isIncognito(local) shouldBe false
        every { globalPreference.get() } returns true
        policy.isIncognito(local) shouldBe true
    }

    @Test
    fun `extension source checks global and captured package membership`() = kotlinx.coroutines.test.runTest {
        every { globalPreference.get() } returns false
        every { extensionPreference.get() } returns setOf("org.example.reader")
        coEvery { extensionManager.getExtensionPackage(42L) } returns "org.example.reader"

        val extension = policy.resolve(42L)
        extension shouldBe HomeFeedbackSourceIdentity.Extension(42L, "org.example.reader")
        policy.isIncognito(extension) shouldBe true

        coEvery { extensionManager.getExtensionPackage(42L) } returns null
        policy.isIncognito(extension) shouldBe true

        every { extensionPreference.get() } returns emptySet()
        policy.isIncognito(extension) shouldBe false
        every { globalPreference.get() } returns true
        policy.isIncognito(extension) shouldBe true
    }
}
