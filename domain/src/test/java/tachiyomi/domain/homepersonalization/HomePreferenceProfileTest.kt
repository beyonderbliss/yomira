package tachiyomi.domain.homepersonalization

import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import tachiyomi.domain.homefeedback.model.HomeFeedback
import tachiyomi.domain.homefeedback.model.HomeFeedbackPreference
import tachiyomi.domain.homefeedback.model.HomeFeedbackSourceKind
import tachiyomi.domain.manga.model.Manga
import kotlin.time.Instant

class HomePreferenceProfileTest {

    @Test
    fun `profile keeps explicit feedback separate from curated metadata evidence`() {
        val favorite = manga(
            source = 1L,
            url = "/library/title",
            title = "Library title",
            favorite = true,
            genres = listOf("Action", "Drama", " action "),
            author = "Author A",
        )
        val positive = feedback(
            source = 2L,
            url = "/explicit/title",
            preference = HomeFeedbackPreference.MORE_LIKE_THIS,
        )
        val negative = feedback(
            source = 3L,
            url = "/excluded/title",
            preference = HomeFeedbackPreference.NOT_INTERESTED,
            hidden = true,
            alreadyRead = true,
        )

        val profile = HomePreferenceProfileBuilder.build(
            favorites = listOf(favorite),
            feedback = listOf(positive, negative),
        )

        profile.coverage shouldBe HomeProfileCoverage.USABLE
        profile.curatedEntries.map { it.identity } shouldContainExactly listOf(
            HomeSourceEntry(1L, "/library/title"),
        )
        profile.explicitPreferences.map { it.preference } shouldContainExactly listOf(
            HomeFeedbackPreference.MORE_LIKE_THIS,
            HomeFeedbackPreference.NOT_INTERESTED,
        )
        profile.interestDescriptors.map { it.kind to it.value } shouldContainExactlyInAnyOrder listOf(
            HomeDescriptorKind.GENRE to "Action",
            HomeDescriptorKind.GENRE to "Drama",
            HomeDescriptorKind.AUTHOR to "Author A",
        )
        profile.excludedEntries.single().reasons shouldBe setOf(
            HomeExclusionReason.NOT_INTERESTED,
            HomeExclusionReason.HIDDEN_BY_USER,
        )
        profile.alreadyReadEntries shouldBe setOf(HomeSourceEntry(3L, "/excluded/title"))
    }

    @Test
    fun `orphaned explicit feedback remains source-entry scoped evidence`() {
        val orphan = feedback(
            source = 9L,
            url = "/orphan",
            preference = HomeFeedbackPreference.MORE_LIKE_THIS,
            attachedMangaId = null,
        )

        val profile = HomePreferenceProfileBuilder.build(emptyList(), listOf(orphan))

        profile.coverage shouldBe HomeProfileCoverage.USABLE
        profile.explicitPreferences.single().isOrphaned shouldBe true
        profile.explicitPreferences.single().identity shouldBe HomeSourceEntry(9L, "/orphan")
    }

    @Test
    fun `neutral feedback does not become explicit preference evidence`() {
        val profile = HomePreferenceProfileBuilder.build(
            favorites = emptyList(),
            feedback = listOf(feedback(1L, "/neutral", HomeFeedbackPreference.NEUTRAL)),
        )

        profile.coverage shouldBe HomeProfileCoverage.EMPTY
        profile.explicitPreferences shouldBe emptyList()
        profile.excludedEntries shouldBe emptyList()
    }

    @Test
    fun `favorite without usable descriptors creates partial profile`() {
        val profile = HomePreferenceProfileBuilder.build(
            favorites = listOf(manga(1L, "/favorite", "Favorite", favorite = true)),
            feedback = emptyList(),
        )

        profile.coverage shouldBe HomeProfileCoverage.PARTIAL
        profile.curatedEntries.size shouldBe 1
        profile.interestDescriptors shouldBe emptyList()
    }

    @Test
    fun `unread discovery applies all explicit hard exclusions independently`() {
        val candidate = manga(4L, "/candidate", "Candidate")
        val feedback = feedback(
            source = 4L,
            url = "/candidate",
            preference = HomeFeedbackPreference.NOT_INTERESTED,
            hidden = true,
            alreadyRead = true,
        )
        val profile = HomePreferenceProfileBuilder.build(emptyList(), listOf(feedback))

        HomeCandidatePolicy.evaluate(
            candidate,
            profile,
            HomeRecommendationSurface.UNREAD_DISCOVERY,
        ) shouldBe HomeCandidateEligibility.Excluded(
            setOf(
                HomeCandidateExclusion.HIDDEN_BY_USER,
                HomeCandidateExclusion.NOT_INTERESTED,
                HomeCandidateExclusion.ALREADY_READ,
            ),
        )
    }

    @Test
    fun `contextual surface may include already read or library entries but never hidden entries`() {
        val candidate = manga(5L, "/candidate", "Candidate", favorite = true)
        val profile = HomePreferenceProfileBuilder.build(
            favorites = listOf(candidate),
            feedback = listOf(
                feedback(5L, "/candidate", HomeFeedbackPreference.NEUTRAL, hidden = true, alreadyRead = true),
            ),
        )

        HomeCandidatePolicy.evaluate(
            candidate,
            profile,
            HomeRecommendationSurface.CONTEXTUAL,
        ) shouldBe HomeCandidateEligibility.Excluded(
            setOf(HomeCandidateExclusion.HIDDEN_BY_USER),
        )
    }

    @Test
    fun `already read and library membership only exclude unread discovery`() {
        val candidate = manga(6L, "/candidate", "Candidate", favorite = true)
        val profile = HomePreferenceProfileBuilder.build(
            favorites = listOf(candidate),
            feedback = listOf(feedback(6L, "/candidate", alreadyRead = true)),
        )

        HomeCandidatePolicy.evaluate(
            candidate,
            profile,
            HomeRecommendationSurface.UNREAD_DISCOVERY,
        ) shouldBe HomeCandidateEligibility.Excluded(
            setOf(
                HomeCandidateExclusion.ALREADY_READ,
                HomeCandidateExclusion.ALREADY_IN_LIBRARY,
            ),
        )
        HomeCandidatePolicy.evaluate(
            candidate,
            profile,
            HomeRecommendationSurface.CONTEXTUAL,
        ) shouldBe HomeCandidateEligibility.Eligible
    }

    @Test
    fun `library membership comes from exact profile identity even when candidate snapshot is stale`() {
        val libraryEntry = manga(7L, "/saved", "Saved title", favorite = true)
        val staleCandidate = manga(7L, "/saved", "Saved title", favorite = false)
        val profile = HomePreferenceProfileBuilder.build(listOf(libraryEntry), emptyList())
        val identity = HomeSourceEntry(7L, "/saved")

        HomeCandidatePolicy.evaluate(
            staleCandidate,
            profile,
            HomeRecommendationSurface.UNREAD_DISCOVERY,
        ) shouldBe HomeCandidateEligibility.Excluded(
            setOf(HomeCandidateExclusion.ALREADY_IN_LIBRARY),
        )
        HomeRecommendationExplainer.explain(staleCandidate, profile) shouldBe listOf(
            HomeRecommendationExplanation(
                kind = HomeExplanationKind.SAVED_TO_LIBRARY,
                evidenceEntries = listOf(identity),
            ),
        )
    }

    @Test
    fun `explanations retain exact source-entry provenance without title matching`() {
        val libraryEntry = manga(
            source = 10L,
            url = "/saved",
            title = "Original title",
            favorite = true,
            genres = listOf("Mystery"),
        )
        val candidate = manga(
            source = 11L,
            url = "/candidate",
            title = "Completely different title",
            genres = listOf("mystery"),
        )
        val profile = HomePreferenceProfileBuilder.build(listOf(libraryEntry), emptyList())

        HomeRecommendationExplainer.explain(candidate, profile) shouldBe listOf(
            HomeRecommendationExplanation(
                kind = HomeExplanationKind.SHARED_GENRE,
                descriptor = "Mystery",
                evidenceEntries = listOf(HomeSourceEntry(10L, "/saved")),
            ),
        )
    }

    @Test
    fun `explicit positive reason is not erased by missing metadata`() {
        val candidate = manga(12L, "/liked", "Liked")
        val profile = HomePreferenceProfileBuilder.build(
            emptyList(),
            listOf(feedback(12L, "/liked", HomeFeedbackPreference.MORE_LIKE_THIS)),
        )

        HomeRecommendationExplainer.explain(candidate, profile) shouldBe listOf(
            HomeRecommendationExplanation(HomeExplanationKind.MORE_LIKE_THIS),
        )
    }

    private fun manga(
        source: Long,
        url: String,
        title: String,
        favorite: Boolean = false,
        genres: List<String>? = null,
        author: String? = null,
        artist: String? = null,
    ): Manga {
        return Manga.create().copy(
            source = source,
            url = url,
            title = title,
            favoriteAt = if (favorite) Instant.fromEpochMilliseconds(1L) else null,
            genre = genres,
            author = author,
            artist = artist,
        )
    }

    private fun feedback(
        source: Long,
        url: String,
        preference: HomeFeedbackPreference = HomeFeedbackPreference.NEUTRAL,
        hidden: Boolean = false,
        alreadyRead: Boolean = false,
        attachedMangaId: Long? = 1L,
    ): HomeFeedback {
        return HomeFeedback(
            feedbackId = "$source:$url",
            identityNamespace = "source-entry",
            sourceKind = HomeFeedbackSourceKind.LOCAL,
            sourcePackageName = null,
            sourceId = source,
            remoteUrl = url,
            preference = preference,
            alreadyRead = alreadyRead,
            hidden = hidden,
            createdAtEpochMs = 1L,
            updatedAtEpochMs = 1L,
            reboundAtEpochMs = null,
            attachedMangaId = attachedMangaId,
        )
    }
}
