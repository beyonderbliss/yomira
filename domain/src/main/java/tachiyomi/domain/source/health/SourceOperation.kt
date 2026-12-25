package tachiyomi.domain.source.health

/**
 * A source-related operation observed by Yomira.
 *
 * Keep this taxonomy aligned with docs/architecture/source-health-contract.md.
 */
enum class SourceOperation {
    EXTENSION_LOAD,
    REPOSITORY_FETCH,

    MANGA_SEARCH,
    MANGA_DETAILS,
    CHAPTER_LIST,

    PAGE_LIST,
    PAGE_LIST_CACHE_READ,
    PAGE_LIST_CACHE_WRITE,
    IMAGE_URL,
    IMAGE_DOWNLOAD,

    IMAGE_CACHE_READ,
    IMAGE_CACHE_WRITE,
    IMAGE_DECODE,
}
