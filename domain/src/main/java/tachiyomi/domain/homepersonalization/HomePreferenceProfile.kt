package tachiyomi.domain.homepersonalization

import dev.zacsweers.metro.Inject
import tachiyomi.domain.homefeedback.model.HomeFeedback
import tachiyomi.domain.homefeedback.model.HomeFeedbackPreference
import tachiyomi.domain.homefeedback.repository.HomeFeedbackRepository
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.repository.MangaRepository
import java.util.Locale

/**
 * A source-specific entry identity. Deliberately does not normalize URLs or merge sources.
 */
data class HomeSourceEntry(
    val sourceId: Long,
    val remoteUrl: String,
)

enum class HomeDescriptorKind {
    GENRE,
    AUTHOR,
    ARTIST,
}

data class HomeInterestDescriptor(
    val kind: HomeDescriptorKind,
    val value: String,
    val evidenceEntries: List<HomeSourceEntry>,
)

data class HomeCuratedEntry(
    val identity: HomeSourceEntry,
    val title: String,
    val descriptors: List<Pair<HomeDescriptorKind, String>>,
)

data class HomeExplicitPreference(
    val identity: HomeSourceEntry,
    val preference: HomeFeedbackPreference,
    val isOrphaned: Boolean,
)

enum class HomeExclusionReason {
    NOT_INTERESTED,
    HIDDEN_BY_USER,
}

data class HomeExcludedEntry(
    val identity: HomeSourceEntry,
    val reasons: Set<HomeExclusionReason>,
)

enum class HomeProfileCoverage {
    EMPTY,
    PARTIAL,
    USABLE,
}

/**
 * A rebuildable projection of local library curation and explicit Home feedback.
 * It is computed on demand and is not a second persisted source of truth.
 */
data class HomePreferenceProfile(
    val explicitPreferences: List<HomeExplicitPreference>,
    val curatedEntries: List<HomeCuratedEntry>,
    val interestDescriptors: List<HomeInterestDescriptor>,
    val excludedEntries: List<HomeExcludedEntry>,
    val alreadyReadEntries: Set<HomeSourceEntry>,
    val coverage: HomeProfileCoverage,
) {
    fun preferenceFor(identity: HomeSourceEntry): HomeFeedbackPreference? {
        return explicitPreferences.firstOrNull { it.identity == identity }?.preference
    }

    fun exclusionsFor(identity: HomeSourceEntry): Set<HomeExclusionReason> {
        return excludedEntries.firstOrNull { it.identity == identity }?.reasons.orEmpty()
    }

    companion object {
        val Empty = HomePreferenceProfile(
            explicitPreferences = emptyList(),
            curatedEntries = emptyList(),
            interestDescriptors = emptyList(),
            excludedEntries = emptyList(),
            alreadyReadEntries = emptySet(),
            coverage = HomeProfileCoverage.EMPTY,
        )
    }
}

/**
 * Builds the profile from Mihon's current favorites and Yomira's explicit feedback.
 * Reader progress, history, bookmarks, categories, notes, and tracker state are not inputs.
 */
object HomePreferenceProfileBuilder {

    fun build(
        favorites: List<Manga>,
        feedback: List<HomeFeedback>,
    ): HomePreferenceProfile {
        val curatedEntries = favorites
            .map { manga ->
                HomeCuratedEntry(
                    identity = manga.identity(),
                    title = manga.title,
                    descriptors = buildList {
                        manga.genre.orEmpty().forEach { add(HomeDescriptorKind.GENRE to it) }
                        manga.author?.let { add(HomeDescriptorKind.AUTHOR to it) }
                        manga.artist?.let { add(HomeDescriptorKind.ARTIST to it) }
                    }.mapNotNull { (kind, rawValue) ->
                        rawValue.trim().takeIf(String::isNotEmpty)?.let { kind to it }
                    }.distinctBy { (kind, value) -> kind to value.normalized() },
                )
            }
            .sortedWith(compareBy({ it.identity.sourceId }, { it.identity.remoteUrl }))

        val explicitPreferences = feedback
            .filter { it.preference != HomeFeedbackPreference.NEUTRAL }
            .map {
                HomeExplicitPreference(
                    identity = it.identity(),
                    preference = it.preference,
                    isOrphaned = it.isOrphaned,
                )
            }
            .sortedWith(compareBy({ it.identity.sourceId }, { it.identity.remoteUrl }))

        val excludedEntries = feedback
            .mapNotNull { item ->
                buildSet {
                    if (item.preference == HomeFeedbackPreference.NOT_INTERESTED) {
                        add(HomeExclusionReason.NOT_INTERESTED)
                    }
                    if (item.hidden) add(HomeExclusionReason.HIDDEN_BY_USER)
                }.takeIf(Set<HomeExclusionReason>::isNotEmpty)?.let { reasons ->
                    HomeExcludedEntry(item.identity(), reasons)
                }
            }
            .sortedWith(compareBy({ it.identity.sourceId }, { it.identity.remoteUrl }))

        val descriptors = curatedEntries
            .flatMap { entry ->
                entry.descriptors.map { (kind, value) ->
                    DescriptorKey(kind, value.normalized()) to entry.identity
                }
            }
            .groupBy({ it.first }, { it.second })
            .map { (key, evidence) ->
                HomeInterestDescriptor(
                    kind = key.kind,
                    value = curatedEntries.asSequence()
                        .flatMap { it.descriptors.asSequence() }
                        .first { (kind, value) -> kind == key.kind && value.normalized() == key.normalizedValue }
                        .second,
                    evidenceEntries = evidence.distinct().sortedWith(
                        compareBy({ it.sourceId }, { it.remoteUrl }),
                    ),
                )
            }
            .sortedWith(compareBy({ it.kind.ordinal }, { it.value.normalized() }))

        val alreadyReadEntries = feedback
            .filter { it.alreadyRead }
            .map { it.identity() }
            .toSet()

        val coverage = when {
            explicitPreferences.isEmpty() && curatedEntries.isEmpty() -> HomeProfileCoverage.EMPTY
            explicitPreferences.isNotEmpty() || descriptors.isNotEmpty() -> HomeProfileCoverage.USABLE
            else -> HomeProfileCoverage.PARTIAL
        }

        return HomePreferenceProfile(
            explicitPreferences = explicitPreferences,
            curatedEntries = curatedEntries,
            interestDescriptors = descriptors,
            excludedEntries = excludedEntries,
            alreadyReadEntries = alreadyReadEntries,
            coverage = coverage,
        )
    }

    private fun Manga.identity() = HomeSourceEntry(source, url)

    private fun HomeFeedback.identity() = HomeSourceEntry(sourceId, remoteUrl)

    private fun String.normalized() = trim().lowercase(Locale.ROOT)

    private data class DescriptorKey(
        val kind: HomeDescriptorKind,
        val normalizedValue: String,
    )
}

@Inject
class GetHomePreferenceProfile(
    private val mangaRepository: MangaRepository,
    private val homeFeedbackRepository: HomeFeedbackRepository,
) {
    suspend fun await(): HomePreferenceProfile {
        return HomePreferenceProfileBuilder.build(
            favorites = mangaRepository.getFavorites(),
            feedback = homeFeedbackRepository.getAll(),
        )
    }
}

enum class HomeRecommendationSurface {
    UNREAD_DISCOVERY,
    CONTEXTUAL,
}

enum class HomeCandidateExclusion {
    HIDDEN_BY_USER,
    NOT_INTERESTED,
    ALREADY_READ,
    ALREADY_IN_LIBRARY,
}

sealed interface HomeCandidateEligibility {
    data object Eligible : HomeCandidateEligibility

    data class Excluded(
        val reasons: Set<HomeCandidateExclusion>,
    ) : HomeCandidateEligibility
}

/**
 * Applies hard user corrections before any future ranking or ordering.
 * It intentionally returns no score and performs no fuzzy/cross-source identity matching.
 */
object HomeCandidatePolicy {

    fun evaluate(
        candidate: Manga,
        profile: HomePreferenceProfile,
        surface: HomeRecommendationSurface,
    ): HomeCandidateEligibility {
        val identity = HomeSourceEntry(candidate.source, candidate.url)
        val reasons = buildSet {
            val explicitReasons = profile.exclusionsFor(identity)
            if (HomeExclusionReason.HIDDEN_BY_USER in explicitReasons) {
                add(HomeCandidateExclusion.HIDDEN_BY_USER)
            }
            if (HomeExclusionReason.NOT_INTERESTED in explicitReasons) {
                add(HomeCandidateExclusion.NOT_INTERESTED)
            }
            if (
                surface == HomeRecommendationSurface.UNREAD_DISCOVERY &&
                identity in profile.alreadyReadEntries
            ) {
                add(HomeCandidateExclusion.ALREADY_READ)
            }
            if (
                surface == HomeRecommendationSurface.UNREAD_DISCOVERY &&
                (candidate.favorite || profile.curatedEntries.any { it.identity == identity })
            ) {
                add(HomeCandidateExclusion.ALREADY_IN_LIBRARY)
            }
        }
        return if (reasons.isEmpty()) {
            HomeCandidateEligibility.Eligible
        } else {
            HomeCandidateEligibility.Excluded(reasons)
        }
    }
}

enum class HomeExplanationKind {
    MORE_LIKE_THIS,
    SAVED_TO_LIBRARY,
    SHARED_GENRE,
    SHARED_AUTHOR,
    SHARED_ARTIST,
}

data class HomeRecommendationExplanation(
    val kind: HomeExplanationKind,
    val descriptor: String? = null,
    val evidenceEntries: List<HomeSourceEntry> = emptyList(),
)

/**
 * Produces traceable reasons only. No reason is converted into a numeric score.
 */
object HomeRecommendationExplainer {

    fun explain(
        candidate: Manga,
        profile: HomePreferenceProfile,
    ): List<HomeRecommendationExplanation> {
        val identity = HomeSourceEntry(candidate.source, candidate.url)
        val explanations = mutableListOf<HomeRecommendationExplanation>()

        if (profile.preferenceFor(identity) == HomeFeedbackPreference.MORE_LIKE_THIS) {
            explanations += HomeRecommendationExplanation(HomeExplanationKind.MORE_LIKE_THIS)
        }

        if (candidate.favorite || profile.curatedEntries.any { it.identity == identity }) {
            explanations += HomeRecommendationExplanation(
                kind = HomeExplanationKind.SAVED_TO_LIBRARY,
                evidenceEntries = listOf(identity),
            )
        }

        val candidateDescriptors = buildList {
            candidate.genre.orEmpty().forEach { add(HomeDescriptorKind.GENRE to it) }
            candidate.author?.let { add(HomeDescriptorKind.AUTHOR to it) }
            candidate.artist?.let { add(HomeDescriptorKind.ARTIST to it) }
        }.mapNotNull { (kind, value) ->
            value.trim().takeIf(String::isNotEmpty)?.let { kind to it }
        }

        candidateDescriptors.forEach { (kind, value) ->
            val evidence = profile.interestDescriptors.firstOrNull {
                it.kind == kind && it.value.equals(value, ignoreCase = true) &&
                    it.evidenceEntries.any { sourceEntry -> sourceEntry != identity }
            } ?: return@forEach

            val explanationKind = when (kind) {
                HomeDescriptorKind.GENRE -> HomeExplanationKind.SHARED_GENRE
                HomeDescriptorKind.AUTHOR -> HomeExplanationKind.SHARED_AUTHOR
                HomeDescriptorKind.ARTIST -> HomeExplanationKind.SHARED_ARTIST
            }
            val explanation = HomeRecommendationExplanation(
                kind = explanationKind,
                descriptor = evidence.value,
                evidenceEntries = evidence.evidenceEntries.filterNot { it == identity },
            )
            if (explanation !in explanations) explanations += explanation
        }

        return explanations
    }
}
