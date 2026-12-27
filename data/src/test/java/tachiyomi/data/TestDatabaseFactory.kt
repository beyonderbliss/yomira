package tachiyomi.data

import app.cash.sqldelight.async.coroutines.synchronous
import app.cash.sqldelight.db.SqlDriver

/**
 * Builds the generated database with the same adapters as production, using a
 * caller-owned in-memory driver. Kept in test sources so production wiring is
 * not changed just to support repository tests.
 */
internal fun createTestDatabase(driver: SqlDriver): Database {
    Database.Schema.synchronous().create(driver).value

    return Database(
        driver = driver,
        historyAdapter = History.Adapter(
            read_atAdapter = InstantColumnAdapter,
        ),
        mangaAdapter = Manga.Adapter(
            remote_genreAdapter = StringListColumnAdapter,
            remote_statusAdapter = MangaStatusColumnAdapter,
            remote_update_strategyAdapter = UpdateStrategyColumnAdapter,
            remote_memoAdapter = MemoColumnAdapter,
            remote_alt_titlesAdapter = StringListColumnAdapter,
            remote_content_ratingAdapter = ContentRatingColumnAdapter,
            remote_ratingAdapter = MangaRatingColumnAdapter,
            remote_external_linksAdapter = ExternalLinksColumnAdapter,
            remote_extra_infoAdapter = ExtraInfoColumnAdapter,
            remote_trackersAdapter = MangaTrackersColumnAdapter,
            remote_statsAdapter = MangaStatsColumnAdapter,
            user_favorite_atAdapter = InstantColumnAdapter,
            state_chapter_last_updateAdapter = InstantColumnAdapter,
            state_chapter_next_updateAdapter = InstantColumnAdapter,
            state_cover_last_modifiedAdapter = InstantColumnAdapter,
        ),
        chapterAdapter = Chapter.Adapter(
            remote_scanlatorsAdapter = StringListColumnAdapter,
            remote_unlock_atAdapter = InstantColumnAdapter,
            remote_thumbnailAdapter = ChapterThumbnailColumnAdapter,
            remote_statsAdapter = ChapterStatsColumnAdapter,
            remote_date_uploadAdapter = InstantColumnAdapter,
            remote_memoAdapter = MemoColumnAdapter,
            user_last_page_readAdapter = IntColumnAdapter,
            state_date_fetchAdapter = InstantColumnAdapter,
        ),
        manga_trackAdapter = Manga_track.Adapter(
            start_dateAdapter = InstantColumnAdapter,
            finish_dateAdapter = InstantColumnAdapter,
        ),
    )
}
