package tachiyomi.data.source

import androidx.paging.PagingState
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.source.model.FilterList
import eu.kanade.tachiyomi.network.HttpException
import eu.kanade.tachiyomi.source.model.MangasPage
import eu.kanade.tachiyomi.source.online.HttpSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import mihon.domain.manga.model.toDomainManga
import tachiyomi.domain.manga.interactor.NetworkToLocalManga
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.source.health.ObservationOrigin
import tachiyomi.domain.source.health.SourceFailureClass
import tachiyomi.domain.source.health.SourceObservation
import tachiyomi.domain.source.health.SourceOperation
import tachiyomi.domain.source.health.SourceOperationOutcome
import tachiyomi.domain.source.repository.SourcePagingSource
import tachiyomi.source.local.isLocal
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.UUID

class SourceSearchPagingSource(
    source: suspend () -> Source,
    private val query: String,
    private val filters: FilterList,
    networkToLocalManga: NetworkToLocalManga,
    sourceObservation: SourceObservation,
) : BaseSourcePagingSource(source, networkToLocalManga, sourceObservation) {
    override suspend fun requestNextPage(source: Source, currentPage: Int): MangasPage {
        return source.getSearchManga(currentPage, query, filters)
    }
}

class SourcePopularPagingSource(
    source: suspend () -> Source,
    networkToLocalManga: NetworkToLocalManga,
) : BaseSourcePagingSource(source, networkToLocalManga) {
    override suspend fun requestNextPage(source: Source, currentPage: Int): MangasPage {
        return source.getPopularManga(currentPage)
    }
}

class SourceLatestPagingSource(
    source: suspend () -> Source,
    networkToLocalManga: NetworkToLocalManga,
) : BaseSourcePagingSource(source, networkToLocalManga) {
    override suspend fun requestNextPage(source: Source, currentPage: Int): MangasPage {
        return source.getLatestUpdates(currentPage)
    }
}

abstract class BaseSourcePagingSource(
    private val source: suspend () -> Source,
    private val networkToLocalManga: NetworkToLocalManga,
    private val sourceObservation: SourceObservation? = null,
) : SourcePagingSource() {

    private val seenManga = hashSetOf<String>()

    abstract suspend fun requestNextPage(source: Source, currentPage: Int): MangasPage

    override suspend fun load(params: LoadParams<Long>): LoadResult<Long, Manga> {
        val page = params.key ?: 1

        return try {
            val source = source()
            val mangasPage = withContext(Dispatchers.IO) {
                val startedAt = System.currentTimeMillis()
                val correlationId = UUID.randomUUID().toString()
                val result = try {
                    requestNextPage(source, page.toInt()).also {
                        sourceObservation?.observe(
                            operation = SourceOperation.MANGA_SEARCH,
                            outcome = SourceOperationOutcome.SUCCESS,
                            origin = source.observationOrigin(),
                            sourceId = source.id,
                            correlationId = correlationId,
                            durationMs = System.currentTimeMillis() - startedAt,
                        )
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    sourceObservation?.observe(
                        operation = SourceOperation.MANGA_SEARCH,
                        outcome = SourceOperationOutcome.FAILURE,
                        origin = source.observationOrigin(),
                        sourceId = source.id,
                        correlationId = correlationId,
                        durationMs = System.currentTimeMillis() - startedAt,
                        failureClass = e.toSourceFailureClass(),
                        httpStatusCode = (e as? HttpException)?.code,
                        exceptionType = e.javaClass.simpleName,
                    )
                    throw e
                }
                result.takeIf { it.mangas.isNotEmpty() } ?: throw NoResultsException()
            }

            val manga = mangasPage.mangas
                .map { it.toDomainManga(source.id) }
                .filter { seenManga.add(it.url) }
                .let { networkToLocalManga(it) }

            LoadResult.Page(
                data = manga,
                prevKey = null,
                nextKey = if (mangasPage.hasNextPage) page + 1 else null,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            LoadResult.Error(e)
        }
    }

    override fun getRefreshKey(state: PagingState<Long, Manga>): Long? {
        return state.anchorPosition?.let { anchorPosition ->
            val anchorPage = state.closestPageToPosition(anchorPosition)
            anchorPage?.prevKey ?: anchorPage?.nextKey
        }
    }
}

class NoResultsException : Exception()

private fun Source.observationOrigin(): ObservationOrigin = when {
    this is HttpSource -> ObservationOrigin.NETWORK
    isLocal() -> ObservationOrigin.LOCAL
    else -> ObservationOrigin.UNKNOWN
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
