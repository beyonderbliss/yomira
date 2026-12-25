package mihon.domain.source.interactor

import dev.zacsweers.metro.Inject
import eu.kanade.domain.chapter.interactor.SyncChaptersWithSource
import eu.kanade.domain.chapter.model.toSChapter
import eu.kanade.domain.manga.model.hasCustomCover
import eu.kanade.domain.manga.model.toSManga
import eu.kanade.tachiyomi.data.cache.CoverCache
import eu.kanade.tachiyomi.data.download.DownloadManager
import eu.kanade.tachiyomi.extension.ExtensionManager
import eu.kanade.tachiyomi.network.HttpException
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.source.online.HttpSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import logcat.LogPriority
import mihon.domain.manga.model.toDomain
import mihon.domain.source.models.RemoteMangaUpdate
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.chapter.repository.ChapterRepository
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.MangaRemoteUpdate
import tachiyomi.domain.manga.model.MangaStatus
import tachiyomi.domain.manga.repository.MangaRepository
import tachiyomi.domain.source.health.ObservationOrigin
import tachiyomi.domain.source.health.SourceFailureClass
import tachiyomi.domain.source.health.SourceObservation
import tachiyomi.domain.source.health.SourceOperation
import tachiyomi.domain.source.health.SourceOperationOutcome
import tachiyomi.domain.source.service.SourceManager
import tachiyomi.source.local.isLocal
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.UUID
import kotlin.time.Clock
import kotlin.time.Instant

@Inject
class UpdateMangaFromRemote(
    private val sourceManager: SourceManager,
    private val extensionManager: ExtensionManager,
    private val sourceObservation: SourceObservation,
    private val chapterRepository: ChapterRepository,
    private val mangaRepository: MangaRepository,
    private val syncChaptersWithSource: SyncChaptersWithSource,
    private val coverCache: CoverCache,
    private val libraryPreferences: LibraryPreferences,
    private val downloadManager: DownloadManager,
) {
    suspend operator fun invoke(
        manga: Manga,
        updateDetails: Boolean = false,
        updateChapters: Boolean = false,
        manualFetch: Boolean = false,
        fetchWindow: ClosedRange<Instant>? = null,
    ): Result<RemoteMangaUpdate> {
        val source = sourceManager.getOrStub(manga.source)
        return invoke(
            source = source,
            manga = manga,
            updateDetails = updateDetails,
            updateChapters = updateChapters,
            manualFetch = manualFetch,
            fetchWindow = fetchWindow,
        )
    }

    suspend operator fun invoke(
        source: Source,
        manga: Manga,
        updateDetails: Boolean = false,
        updateChapters: Boolean = false,
        manualFetch: Boolean = false,
        fetchWindow: ClosedRange<Instant>? = null,
    ): Result<RemoteMangaUpdate> = withContext(Dispatchers.IO) {
        try {
            val chapters = chapterRepository.getChapterByMangaId(manga.id)
                .sortedBy { it.sourceOrder }
            val update = source.getMangaUpdate(
                manga = manga.toSManga(),
                chapters = chapters.map(Chapter::toSChapter),
                fetchDetails = true,
                fetchChapters = updateChapters,
            )
            val newChapters = coroutineScope {
                val chapterCorrelationId = UUID.randomUUID().toString()
                val chapterExtensionId = if (updateChapters) extensionManager.getExtensionPackage(source.id) else null
                val chapterOrigin = when {
                    source is HttpSource -> ObservationOrigin.NETWORK
                    source.isLocal() -> ObservationOrigin.LOCAL
                    else -> ObservationOrigin.UNKNOWN
                }
                val sourceChapters = async {
                    if (!updateChapters) return@async update.chapters()

                    val startedAt = System.currentTimeMillis()
                    try {
                        update.chapters().also { fetchedChapters ->
                            val emptyResult = fetchedChapters.isEmpty() && !source.isLocal()
                            sourceObservation.observe(
                                operation = SourceOperation.CHAPTER_LIST,
                                outcome = if (emptyResult) {
                                    SourceOperationOutcome.FAILURE
                                } else {
                                    SourceOperationOutcome.SUCCESS
                                },
                                origin = chapterOrigin,
                                sourceId = source.id,
                                extensionId = chapterExtensionId,
                                correlationId = chapterCorrelationId,
                                durationMs = System.currentTimeMillis() - startedAt,
                                failureClass = if (emptyResult) {
                                    SourceFailureClass.EMPTY_RESULT
                                } else {
                                    null
                                },
                            )
                        }
                    } catch (e: Throwable) {
                        if (e is CancellationException) throw e
                        sourceObservation.observe(
                            operation = SourceOperation.CHAPTER_LIST,
                            outcome = SourceOperationOutcome.FAILURE,
                            origin = chapterOrigin,
                            sourceId = source.id,
                            extensionId = chapterExtensionId,
                            correlationId = chapterCorrelationId,
                            durationMs = System.currentTimeMillis() - startedAt,
                            failureClass = e.toSourceFailureClass(),
                            httpStatusCode = (e as? HttpException)?.code,
                            exceptionType = e.javaClass.simpleName,
                        )
                        throw e
                    }
                }
                val detailsCorrelationId = UUID.randomUUID().toString()
                val detailsStartedAt = System.currentTimeMillis()
                val detailsOrigin = when {
                    source is HttpSource -> ObservationOrigin.NETWORK
                    source.isLocal() -> ObservationOrigin.LOCAL
                    else -> ObservationOrigin.UNKNOWN
                }
                val fetchedManga = try {
                    update.manga().also {
                        sourceObservation.observe(
                            operation = SourceOperation.MANGA_DETAILS,
                            outcome = SourceOperationOutcome.SUCCESS,
                            origin = detailsOrigin,
                            sourceId = source.id,
                            extensionId = extensionManager.getExtensionPackage(source.id),
                            correlationId = detailsCorrelationId,
                            durationMs = System.currentTimeMillis() - detailsStartedAt,
                        )
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    sourceObservation.observe(
                        operation = SourceOperation.MANGA_DETAILS,
                        outcome = SourceOperationOutcome.FAILURE,
                        origin = detailsOrigin,
                        sourceId = source.id,
                        extensionId = extensionManager.getExtensionPackage(source.id),
                        correlationId = detailsCorrelationId,
                        durationMs = System.currentTimeMillis() - detailsStartedAt,
                        failureClass = e.toSourceFailureClass(),
                        httpStatusCode = (e as? HttpException)?.code,
                        exceptionType = e.javaClass.simpleName,
                    )
                    throw e
                }
                val remoteManga = if (updateDetails) {
                    fetchedManga
                } else {
                    manga.toSManga().apply { memo = fetchedManga.memo }
                }
                val language = (remoteManga.language?.takeIf { it.isNotEmpty() } ?: source.language).lowercase()
                awaitUpdateFromSource(manga, remoteManga, language, manualFetch)
                syncChaptersWithSource.await(
                    rawSourceChapters = sourceChapters.await(),
                    manga = manga.copy(language = language),
                    source = source,
                    manualFetch = manualFetch,
                    fetchWindow = fetchWindow,
                )
            }
            val updatedManga = mangaRepository.getMangaById(manga.id)

            Result.success(RemoteMangaUpdate(manga = updatedManga, newChapters = newChapters))
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, e)
            Result.failure(e)
        }
    }

    @IgnorableReturnValue
    private suspend fun awaitUpdateFromSource(
        localManga: Manga,
        remoteManga: SManga,
        language: String,
        manualFetch: Boolean,
    ): Boolean {
        val remoteTitle = remoteManga.title

        // if the manga isn't a favorite (or 'update titles' preference is enabled), set its title from source and update in db
        val title =
            if (remoteTitle.isNotEmpty() && (!localManga.favorite || libraryPreferences.updateMangaTitles.get())) {
                remoteTitle
            } else {
                null
            }

        val coverLastModified = when {
            // Never refresh covers if the url is empty to avoid "losing" existing covers
            remoteManga.thumbnail_url.isNullOrEmpty() -> null
            !manualFetch && localManga.thumbnailUrl == remoteManga.thumbnail_url -> null
            localManga.isLocal() -> Clock.System.now()
            localManga.hasCustomCover(coverCache) -> {
                coverCache.deleteFromCache(localManga, false)
                null
            }
            else -> {
                coverCache.deleteFromCache(localManga, false)
                Clock.System.now()
            }
        }

        val thumbnailUrl = remoteManga.thumbnail_url?.takeIf { it.isNotEmpty() }

        val success = mangaRepository.updateRemote(
            MangaRemoteUpdate(
                id = localManga.id,
                title = title,
                coverLastModified = coverLastModified,
                author = remoteManga.author,
                artist = remoteManga.artist,
                description = remoteManga.description,
                genre = remoteManga.genres.ifEmpty { null },
                thumbnailUrl = thumbnailUrl,
                altTitles = remoteManga.altTitles,
                banner = remoteManga.banner?.takeIf { it.isNotEmpty() },
                language = language,
                contentRating = remoteManga.contentRating?.toDomain(),
                rating = remoteManga.rating?.toDomain(),
                preferredReadingMode = remoteManga.readingMode?.toDomain(),
                originalLanguage = remoteManga.originalLanguage?.ifEmpty { null }?.lowercase(),
                externalLinks = remoteManga.externalLinks.toDomain(),
                extraInfo = remoteManga.extraInfo.toDomain(),
                trackers = remoteManga.trackers.toDomain(),
                stats = remoteManga.stats.toDomain(),
                status = MangaStatus.fromCode(remoteManga.status),
                updateStrategy = remoteManga.update_strategy,
                initialized = true,
                memo = remoteManga.memo,
            ),
        )
        if (success && title != null) {
            downloadManager.renameManga(localManga, title)
        }
        return success
    }
}

private fun Throwable.toSourceFailureClass(): SourceFailureClass = when (this) {
    is HttpException -> when (code) {
        401, 403 -> SourceFailureClass.HTTP_ACCESS_DENIED
        404 -> SourceFailureClass.RESOURCE_NOT_FOUND
        429 -> SourceFailureClass.HTTP_RATE_LIMITED
        else -> SourceFailureClass.UNKNOWN_FAILURE
    }
    is UnknownHostException -> SourceFailureClass.DNS_FAILURE
    is SocketTimeoutException -> SourceFailureClass.TIMEOUT
    is ConnectException -> SourceFailureClass.CONNECTION_FAILURE
    is IOException -> SourceFailureClass.CONNECTION_INTERRUPTED
    else -> SourceFailureClass.UNKNOWN_FAILURE
}
