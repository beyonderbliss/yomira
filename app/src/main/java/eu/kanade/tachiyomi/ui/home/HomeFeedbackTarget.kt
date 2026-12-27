package eu.kanade.tachiyomi.ui.home

import tachiyomi.domain.manga.model.Manga

/**
 * UI-facing identity for explicit Home feedback.
 *
 * Keep this source-entry pair aligned with HomeFeedbackRepository; a local manga row ID is
 * only a lookup handle and must never become the persisted feedback identity.
 */
internal data class HomeFeedbackTarget(
    val sourceId: Long,
    val remoteUrl: String,
)

internal fun Manga.toHomeFeedbackTarget(): HomeFeedbackTarget = HomeFeedbackTarget(
    sourceId = source,
    remoteUrl = url,
)
