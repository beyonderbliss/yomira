package mihon.data.cache

import android.content.Context
import android.text.format.Formatter
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.ui.reader.model.DownloadStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import logcat.LogPriority
import mihon.core.common.cache.TtlDiskCache
import mihon.core.metro.AppCoroutineScope
import okhttp3.Response
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.source.health.CacheContext
import tachiyomi.domain.source.health.ObservationOrigin
import tachiyomi.domain.source.health.SourceFailureClass
import tachiyomi.domain.source.health.SourceObservation
import tachiyomi.domain.source.health.SourceOperation
import tachiyomi.domain.source.health.SourceOperationOutcome
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.UUID
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours

/**
 * The page lists and images of chapters read online.
 *
 * Page lists expire soon, as sources sign or rotate their image URLs. Images last longer.
 */
@Inject
@SingleIn(AppScope::class)
class ChapterCache(
    private val context: Context,
    private val json: Json,
    private val sourceObservation: SourceObservation,
    @AppCoroutineScope scope: CoroutineScope,
) {

    private val root = File(context.cacheDir, "chapter_cache")

    // Out of the cache directory, so the system clearing that leaves the indexes
    private val indexes = File(context.noBackupFilesDir, "chapter_cache")

    private val pageLists = TtlDiskCache(File(root, "pages"), File(indexes, "pages.index"), 1.hours, scope)

    private val images = TtlDiskCache(File(root, "images"), File(indexes, "images.index"), 1.days, scope)

    init {
        scope.launch {
            pageLists.warmUp()
            images.warmUp()
        }
    }

    suspend fun readableSize(): String = Formatter.formatFileSize(context, pageLists.totalSize() + images.totalSize())

    suspend fun getPageList(
        chapter: Chapter,
        correlationId: String = UUID.randomUUID().toString(),
    ): List<Page>? {
        val startedAt = System.currentTimeMillis()
        val input = try {
            pageLists.open(chapter.key)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            observeCache(
                SourceOperation.PAGE_LIST_CACHE_READ,
                SourceOperationOutcome.FAILURE,
                SourceFailureClass.CACHE_FAILURE,
                startedAt,
                exceptionType = e.javaClass.simpleName,
                correlationId = correlationId,
            )
            throw e
        }
        if (input == null) {
            observeCache(
                SourceOperation.PAGE_LIST_CACHE_READ,
                SourceOperationOutcome.SKIPPED,
                startedAt = startedAt,
                cacheHit = false,
                correlationId = correlationId,
            )
            return null
        }
        return try {
            json.decodeFromString<List<Page>>(
                withContext(Dispatchers.IO) { input.bufferedReader().use { it.readText() } },
            ).also {
                observeCache(
                    SourceOperation.PAGE_LIST_CACHE_READ,
                    SourceOperationOutcome.SUCCESS,
                    startedAt = startedAt,
                    cacheHit = true,
                    correlationId = correlationId,
                )
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            observeCache(
                SourceOperation.PAGE_LIST_CACHE_READ,
                SourceOperationOutcome.FAILURE,
                SourceFailureClass.CACHE_FAILURE,
                startedAt,
                cacheHit = true,
                exceptionType = e.javaClass.simpleName,
                correlationId = correlationId,
            )
            logcat(LogPriority.WARN, e) { "Failed to read page list from cache" }
            pageLists.remove(chapter.key)
            null
        }
    }

    suspend fun putPageList(chapter: Chapter, pages: List<Page>) {
        val startedAt = System.currentTimeMillis()
        try {
            val value = json.encodeToString(pages).toByteArray()
            pageLists.put(chapter.key) { it.write(value) }
            observeCache(
                SourceOperation.PAGE_LIST_CACHE_WRITE,
                SourceOperationOutcome.SUCCESS,
                startedAt = startedAt,
                cacheHit = false,
            )
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            observeCache(
                SourceOperation.PAGE_LIST_CACHE_WRITE,
                SourceOperationOutcome.FAILURE,
                SourceFailureClass.CACHE_FAILURE,
                startedAt,
                cacheHit = false,
                exceptionType = e.javaClass.simpleName,
            )
            logcat(LogPriority.WARN, e) { "Failed to put page list to cache" }
        }
    }

    suspend fun isImageInCache(imageUrl: String): Boolean = imageUrl in images

    /**
     * The image's file, or null when it isn't cached.
     */
    suspend fun getImageFile(
        imageUrl: String,
        correlationId: String = UUID.randomUUID().toString(),
    ): File? {
        val startedAt = System.currentTimeMillis()
        return try {
            images.get(imageUrl).also { file ->
                observeCache(
                    SourceOperation.IMAGE_CACHE_READ,
                    if (file == null) SourceOperationOutcome.SKIPPED else SourceOperationOutcome.SUCCESS,
                    startedAt = startedAt,
                    cacheHit = file != null,
                    correlationId = correlationId,
                )
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            observeCache(
                SourceOperation.IMAGE_CACHE_READ,
                SourceOperationOutcome.FAILURE,
                SourceFailureClass.CACHE_FAILURE,
                startedAt,
                exceptionType = e.javaClass.simpleName,
                correlationId = correlationId,
            )
            throw e
        }
    }

    /**
     * Opens the image, or returns null when it isn't cached.
     */
    suspend fun openImage(imageUrl: String): InputStream? = images.open(imageUrl)

    suspend fun removeImage(imageUrl: String) {
        images.remove(imageUrl)
    }

    /**
     * Stores the image [response] holds, and closes it.
     *
     * @param live also receives the bytes as they arrive.
     */
    @Throws(IOException::class)
    suspend fun putImage(
        imageUrl: String,
        response: Response,
        live: DownloadStream? = null,
        correlationId: String = UUID.randomUUID().toString(),
    ): File {
        val startedAt = System.currentTimeMillis()
        return try {
            response.body.use { body ->
                live?.reserve(body.contentLength())
                images.put(imageUrl) { out ->
                    body.source().use { source ->
                        val buffer = ByteArray(1 shl 16)
                        while (true) {
                            val n = try {
                                source.read(buffer)
                            } catch (e: IOException) {
                                throw ImageResponseReadException(e)
                            }
                            if (n < 0) break
                            out.write(buffer, 0, n)
                            live?.append(buffer, 0, n)
                        }
                    }
                }
            }.also {
                observeCache(
                    SourceOperation.IMAGE_CACHE_WRITE,
                    SourceOperationOutcome.SUCCESS,
                    startedAt = startedAt,
                    cacheHit = false,
                    correlationId = correlationId,
                )
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (e is ImageResponseReadException) throw e
            observeCache(
                SourceOperation.IMAGE_CACHE_WRITE,
                SourceOperationOutcome.FAILURE,
                SourceFailureClass.CACHE_FAILURE,
                startedAt,
                cacheHit = false,
                exceptionType = e.javaClass.simpleName,
                correlationId = correlationId,
            )
            throw e
        }
    }

    private suspend fun observeCache(
        operation: SourceOperation,
        outcome: SourceOperationOutcome,
        failureClass: SourceFailureClass? = null,
        startedAt: Long,
        cacheHit: Boolean? = null,
        exceptionType: String? = null,
        correlationId: String = UUID.randomUUID().toString(),
    ) {
        sourceObservation.observe(
            operation = operation,
            outcome = outcome,
            origin = ObservationOrigin.CACHE,
            correlationId = correlationId,
            durationMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(0),
            failureClass = failureClass,
            exceptionType = exceptionType,
            cacheContext = CacheContext(used = true, cacheHit = cacheHit),
        )
    }

    /**
     * Removes everything, returning how many entries there were.
     */
    @IgnorableReturnValue
    suspend fun clear(): Int = pageLists.clear() + images.clear()

    private val Chapter.key: String
        get() = "$mangaId$url"
}

/** Marks a response-body read failure separately from a local cache write failure. */
class ImageResponseReadException(cause: IOException) : IOException("Failed to read image response body", cause)
