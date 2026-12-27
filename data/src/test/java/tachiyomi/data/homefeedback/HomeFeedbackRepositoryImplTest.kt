package tachiyomi.data.homefeedback

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import tachiyomi.data.Database
import tachiyomi.data.createTestDatabase
import tachiyomi.data.manga.MangaRepositoryImpl
import tachiyomi.domain.homefeedback.model.HomeFeedbackLifecycleResult
import tachiyomi.domain.homefeedback.model.HomeFeedbackPreference
import tachiyomi.domain.homefeedback.model.HomeFeedbackSourceKind
import tachiyomi.domain.homefeedback.model.HomeFeedbackWriteResult
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.source.service.HomeFeedbackIncognitoPolicy
import tachiyomi.domain.source.service.HomeFeedbackSourceIdentity
import tachiyomi.domain.source.service.IncognitoWriteCoordinator

class HomeFeedbackRepositoryImplTest {

    private lateinit var driver: JdbcSqliteDriver
    private lateinit var database: Database
    private lateinit var policy: FakeIncognitoPolicy
    private lateinit var coordinator: IncognitoWriteCoordinator
    private lateinit var repository: HomeFeedbackRepositoryImpl

    @BeforeEach
    fun setUp() {
        driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        database = createTestDatabase(driver)
        policy = FakeIncognitoPolicy()
        coordinator = IncognitoWriteCoordinator()
        repository = HomeFeedbackRepositoryImpl(database, coordinator, policy)
    }

    @AfterEach
    fun tearDown() {
        driver.close()
    }

    @Test
    fun setPreference_createsOneAttachedRecordForExactSourceEntry() = runBlocking {
        insertManga(SOURCE_ID, SOURCE_URL)

        assertEquals(
            HomeFeedbackWriteResult.Saved,
            repository.setPreference(
                SOURCE_ID,
                SOURCE_URL,
                HomeFeedbackPreference.MORE_LIKE_THIS,
                nowEpochMs = 100,
            ),
        )

        val feedback = repository.getBySourceEntry(SOURCE_ID, SOURCE_URL)
        assertNotNull(feedback)
        assertEquals(HomeFeedbackPreference.MORE_LIKE_THIS, feedback?.preference)
        assertEquals(SOURCE_ID, feedback?.sourceId)
        assertEquals(SOURCE_URL, feedback?.remoteUrl)
        assertEquals(HomeFeedbackSourceKind.EXTENSION, feedback?.sourceKind)
        assertEquals(PACKAGE_NAME, feedback?.sourcePackageName)
        assertNotNull(feedback?.attachedMangaId)
        assertFalse(feedback?.isOrphaned ?: true)
        assertEquals(1, repository.getAll().size)
    }

    @Test
    fun localSourceStoresLocalKindWithoutAnExtensionPackage() = runBlocking {
        insertManga(LOCAL_SOURCE_ID, SOURCE_URL)

        assertEquals(
            HomeFeedbackWriteResult.Saved,
            repository.setHidden(LOCAL_SOURCE_ID, SOURCE_URL, true, 100),
        )

        val feedback = repository.getBySourceEntry(LOCAL_SOURCE_ID, SOURCE_URL)
        assertEquals(HomeFeedbackSourceKind.LOCAL, feedback?.sourceKind)
        assertNull(feedback?.sourcePackageName)
    }

    @Test
    fun preferenceStanceIsExclusiveAndRepeatedSelectionIsIdempotent() = runBlocking {
        insertManga(SOURCE_ID, SOURCE_URL)

        repository.setPreference(SOURCE_ID, SOURCE_URL, HomeFeedbackPreference.MORE_LIKE_THIS, 100)
        assertEquals(
            HomeFeedbackWriteResult.Saved,
            repository.setPreference(SOURCE_ID, SOURCE_URL, HomeFeedbackPreference.NOT_INTERESTED, 90),
        )

        val changed = repository.getBySourceEntry(SOURCE_ID, SOURCE_URL)
        assertEquals(HomeFeedbackPreference.NOT_INTERESTED, changed?.preference)
        assertEquals(101L, changed?.updatedAtEpochMs)

        assertEquals(
            HomeFeedbackWriteResult.NoChange,
            repository.setPreference(SOURCE_ID, SOURCE_URL, HomeFeedbackPreference.NOT_INTERESTED, 200),
        )
        assertEquals(101L, repository.getBySourceEntry(SOURCE_ID, SOURCE_URL)?.updatedAtEpochMs)
    }

    @Test
    fun clearingPreferenceReturnsToNeutralWithoutChangingOtherDimensions() = runBlocking {
        insertManga(SOURCE_ID, SOURCE_URL)

        repository.setPreference(SOURCE_ID, SOURCE_URL, HomeFeedbackPreference.MORE_LIKE_THIS, 100)
        repository.setAlreadyRead(SOURCE_ID, SOURCE_URL, true, 110)
        repository.setHidden(SOURCE_ID, SOURCE_URL, true, 120)

        assertEquals(
            HomeFeedbackWriteResult.Saved,
            repository.setPreference(SOURCE_ID, SOURCE_URL, HomeFeedbackPreference.NEUTRAL, 130),
        )

        val updated = repository.getBySourceEntry(SOURCE_ID, SOURCE_URL)
        assertEquals(HomeFeedbackPreference.NEUTRAL, updated?.preference)
        assertTrue(updated?.alreadyRead == true)
        assertTrue(updated?.hidden == true)
        assertEquals(130L, updated?.updatedAtEpochMs)
    }

    @Test
    fun alreadyReadAndHiddenRemainIndependentFromPreference() = runBlocking {
        insertManga(SOURCE_ID, SOURCE_URL)

        repository.setPreference(SOURCE_ID, SOURCE_URL, HomeFeedbackPreference.MORE_LIKE_THIS, 100)
        repository.setAlreadyRead(SOURCE_ID, SOURCE_URL, true, 110)
        repository.setHidden(SOURCE_ID, SOURCE_URL, true, 120)

        val feedback = repository.getBySourceEntry(SOURCE_ID, SOURCE_URL)
        assertEquals(HomeFeedbackPreference.MORE_LIKE_THIS, feedback?.preference)
        assertEquals(true, feedback?.alreadyRead)
        assertEquals(true, feedback?.hidden)

        repository.setAlreadyRead(SOURCE_ID, SOURCE_URL, false, 130)
        val updated = repository.getBySourceEntry(SOURCE_ID, SOURCE_URL)
        assertEquals(HomeFeedbackPreference.MORE_LIKE_THIS, updated?.preference)
        assertEquals(false, updated?.alreadyRead)
        assertEquals(true, updated?.hidden)
    }

    @Test
    fun incognitoBlocksMutationWithoutCreatingFeedback() = runBlocking {
        insertManga(SOURCE_ID, SOURCE_URL)
        policy.incognitoPackages += PACKAGE_NAME

        assertEquals(
            HomeFeedbackWriteResult.IncognitoBlocked,
            repository.setHidden(SOURCE_ID, SOURCE_URL, true, 100),
        )
        assertNull(repository.getBySourceEntry(SOURCE_ID, SOURCE_URL))
    }

    @Test
    fun mutationWaitsForSharedCoordinatorAndObservesIncognitoActivation() = runBlocking {
        insertManga(SOURCE_ID, SOURCE_URL)
        val lockEntered = CompletableDeferred<Unit>()
        val releaseLock = CompletableDeferred<Unit>()

        val holder = async {
            coordinator.withLock {
                lockEntered.complete(Unit)
                releaseLock.await()
            }
        }
        lockEntered.await()

        val write = async {
            repository.setHidden(SOURCE_ID, SOURCE_URL, true, 100)
        }
        yield()
        assertFalse(write.isCompleted)

        policy.incognitoPackages += PACKAGE_NAME
        releaseLock.complete(Unit)
        holder.await()

        assertEquals(HomeFeedbackWriteResult.IncognitoBlocked, write.await())
        assertNull(repository.getBySourceEntry(SOURCE_ID, SOURCE_URL))
    }

    @Test
    fun unresolvedSourceIdentityFailsClosed() = runBlocking {
        insertManga(SOURCE_ID, SOURCE_URL)
        policy.unresolvedSources += SOURCE_ID

        assertEquals(
            HomeFeedbackWriteResult.IncognitoBlocked,
            repository.setHidden(SOURCE_ID, SOURCE_URL, true, 100),
        )
        assertNull(repository.getBySourceEntry(SOURCE_ID, SOURCE_URL))
    }

    @Test
    fun missingMangaEntryCannotCreateFeedback() = runBlocking {
        assertEquals(
            HomeFeedbackWriteResult.SourceEntryMissing,
            repository.setHidden(SOURCE_ID, SOURCE_URL, true, 100),
        )
        assertTrue(repository.getAll().isEmpty())
    }

    @Test
    fun deletingMangaRowRetainsFeedbackAsOrphan() = runBlocking {
        insertManga(SOURCE_ID, SOURCE_URL)
        repository.setHidden(SOURCE_ID, SOURCE_URL, true, 100)

        database.mangaQueries.deleteNonLibraryManga(listOf(SOURCE_ID), 0L)

        val feedback = repository.getBySourceEntry(SOURCE_ID, SOURCE_URL)
        assertNotNull(feedback)
        assertTrue(feedback?.isOrphaned ?: false)
        assertNull(feedback?.attachedMangaId)
        assertEquals(true, feedback?.hidden)
        assertEquals(1, repository.getAll().size)
    }

    @Test
    fun deleteOrphanRemovesOnlyTheExpectedDetachedRecord() = runBlocking {
        insertManga(SOURCE_ID, SOURCE_URL)
        repository.setHidden(SOURCE_ID, SOURCE_URL, true, 100)
        val feedback = repository.getBySourceEntry(SOURCE_ID, SOURCE_URL)!!

        database.mangaQueries.deleteNonLibraryManga(listOf(SOURCE_ID), 0L)

        assertEquals(
            HomeFeedbackLifecycleResult.Deleted,
            repository.deleteOrphan(feedback.feedbackId, SOURCE_ID, SOURCE_URL),
        )
        assertTrue(repository.getAll().isEmpty())
    }

    @Test
    fun deleteOrphanRejectsAttachedAndStaleRecords() = runBlocking {
        insertManga(SOURCE_ID, SOURCE_URL)
        repository.setHidden(SOURCE_ID, SOURCE_URL, true, 100)
        val feedback = repository.getBySourceEntry(SOURCE_ID, SOURCE_URL)!!

        assertEquals(
            HomeFeedbackLifecycleResult.NotOrphaned,
            repository.deleteOrphan(feedback.feedbackId, SOURCE_ID, SOURCE_URL),
        )
        assertEquals(
            HomeFeedbackLifecycleResult.StaleRecord,
            repository.deleteOrphan(feedback.feedbackId, SOURCE_ID, "https://source.example/changed"),
        )
        assertEquals(1, repository.getAll().size)
    }

    @Test
    fun rebindRequiresConfirmationAndPreservesFeedbackIdentityAndState() = runBlocking {
        insertManga(SOURCE_ID, SOURCE_URL)
        repository.setPreference(SOURCE_ID, SOURCE_URL, HomeFeedbackPreference.MORE_LIKE_THIS, 100)
        repository.setAlreadyRead(SOURCE_ID, SOURCE_URL, true, 110)
        repository.setHidden(SOURCE_ID, SOURCE_URL, true, 120)
        val original = repository.getBySourceEntry(SOURCE_ID, SOURCE_URL)!!

        database.mangaQueries.deleteNonLibraryManga(listOf(SOURCE_ID), 0L)
        insertManga(OTHER_SOURCE_ID, TARGET_URL)

        assertEquals(
            HomeFeedbackLifecycleResult.ConfirmationRequired,
            repository.rebind(
                original.feedbackId,
                SOURCE_ID,
                SOURCE_URL,
                OTHER_SOURCE_ID,
                TARGET_URL,
                nowEpochMs = 200,
                confirmed = false,
            ),
        )
        assertTrue(repository.getBySourceEntry(SOURCE_ID, SOURCE_URL)?.isOrphaned == true)

        assertEquals(
            HomeFeedbackLifecycleResult.Rebound,
            repository.rebind(
                original.feedbackId,
                SOURCE_ID,
                SOURCE_URL,
                OTHER_SOURCE_ID,
                TARGET_URL,
                nowEpochMs = 200,
                confirmed = true,
            ),
        )

        val rebound = repository.getBySourceEntry(OTHER_SOURCE_ID, TARGET_URL)
        assertEquals(original.feedbackId, rebound?.feedbackId)
        assertEquals(HomeFeedbackSourceKind.EXTENSION, rebound?.sourceKind)
        assertEquals("extension.$OTHER_SOURCE_ID", rebound?.sourcePackageName)
        assertEquals(HomeFeedbackPreference.MORE_LIKE_THIS, rebound?.preference)
        assertTrue(rebound?.alreadyRead == true)
        assertTrue(rebound?.hidden == true)
        assertNotNull(rebound?.reboundAtEpochMs)
        assertNull(repository.getBySourceEntry(SOURCE_ID, SOURCE_URL))
    }

    @Test
    fun rebindRejectsMissingOrOccupiedTargetsAndStaleSelection() = runBlocking {
        insertManga(SOURCE_ID, SOURCE_URL)
        repository.setHidden(SOURCE_ID, SOURCE_URL, true, 100)
        val original = repository.getBySourceEntry(SOURCE_ID, SOURCE_URL)!!
        database.mangaQueries.deleteNonLibraryManga(listOf(SOURCE_ID), 0L)

        assertEquals(
            HomeFeedbackLifecycleResult.TargetMissing,
            repository.rebind(
                original.feedbackId,
                SOURCE_ID,
                SOURCE_URL,
                OTHER_SOURCE_ID,
                TARGET_URL,
                nowEpochMs = 200,
                confirmed = true,
            ),
        )
        insertManga(OTHER_SOURCE_ID, TARGET_URL)
        repository.setPreference(OTHER_SOURCE_ID, TARGET_URL, HomeFeedbackPreference.NOT_INTERESTED, 150)

        assertEquals(
            HomeFeedbackLifecycleResult.TargetAlreadyBound,
            repository.rebind(
                original.feedbackId,
                SOURCE_ID,
                SOURCE_URL,
                OTHER_SOURCE_ID,
                TARGET_URL,
                nowEpochMs = 200,
                confirmed = true,
            ),
        )
        assertEquals(
            HomeFeedbackLifecycleResult.StaleRecord,
            repository.rebind(
                original.feedbackId,
                SOURCE_ID,
                "https://source.example/stale",
                OTHER_SOURCE_ID,
                "https://source.example/other",
                nowEpochMs = 200,
                confirmed = true,
            ),
        )
        assertEquals(2, repository.getAll().size)
    }

    @Test
    fun rebindChecksBothOldAndTargetIncognitoPolicies() = runBlocking {
        insertManga(SOURCE_ID, SOURCE_URL)
        repository.setHidden(SOURCE_ID, SOURCE_URL, true, 100)
        val original = repository.getBySourceEntry(SOURCE_ID, SOURCE_URL)!!
        database.mangaQueries.deleteNonLibraryManga(listOf(SOURCE_ID), 0L)
        insertManga(OTHER_SOURCE_ID, TARGET_URL)

        policy.incognitoPackages += PACKAGE_NAME
        assertEquals(
            HomeFeedbackLifecycleResult.IncognitoBlocked,
            repository.rebind(
                original.feedbackId,
                SOURCE_ID,
                SOURCE_URL,
                OTHER_SOURCE_ID,
                TARGET_URL,
                nowEpochMs = 200,
                confirmed = true,
            ),
        )
        policy.incognitoPackages.clear()
        policy.incognitoPackages += "extension.$OTHER_SOURCE_ID"
        assertEquals(
            HomeFeedbackLifecycleResult.IncognitoBlocked,
            repository.rebind(
                original.feedbackId,
                SOURCE_ID,
                SOURCE_URL,
                OTHER_SOURCE_ID,
                TARGET_URL,
                nowEpochMs = 200,
                confirmed = true,
            ),
        )
        assertTrue(repository.getBySourceEntry(SOURCE_ID, SOURCE_URL)?.isOrphaned == true)
    }

    @Test
    fun clearAllRequiresConfirmationAndRemainsAvailableDuringIncognito() = runBlocking {
        insertManga(SOURCE_ID, SOURCE_URL)
        repository.setHidden(SOURCE_ID, SOURCE_URL, true, 100)
        policy.incognitoPackages += PACKAGE_NAME

        assertEquals(
            HomeFeedbackLifecycleResult.ConfirmationRequired,
            repository.clearAll(confirmed = false),
        )
        assertEquals(1, repository.getAll().size)

        assertEquals(
            HomeFeedbackLifecycleResult.Cleared(1),
            repository.clearAll(confirmed = true),
        )
        assertTrue(repository.getAll().isEmpty())
        assertEquals(HomeFeedbackLifecycleResult.NoChange, repository.clearAll(confirmed = true))
    }

    @Test
    fun sqliteTransactionRollsBackFeedbackInsertAfterFailure() {
        assertThrows(IllegalStateException::class.java) {
            runBlocking {
                database.transaction {
                    database.home_feedbackQueries.insertFeedback(
                        feedbackId = "rollback-record",
                        identityNamespace = "mihon-source-entry/v1",
                        sourceKind = "extension",
                        sourcePackageName = PACKAGE_NAME,
                        sourceId = SOURCE_ID,
                        remoteUrl = SOURCE_URL,
                        preferenceStance = "more_like_this",
                        alreadyRead = false,
                        hidden = false,
                        createdAtEpochMs = 100,
                        updatedAtEpochMs = 100,
                    )
                    error("force transaction rollback")
                }
            }
        }

        runBlocking {
            assertTrue(repository.getAll().isEmpty())
        }
    }

    @Test
    fun sameUrlFromDifferentSourceRemainsASeparateFeedbackSubject() = runBlocking {
        insertManga(SOURCE_ID, SOURCE_URL)
        insertManga(OTHER_SOURCE_ID, SOURCE_URL)

        repository.setPreference(SOURCE_ID, SOURCE_URL, HomeFeedbackPreference.MORE_LIKE_THIS, 100)
        repository.setPreference(OTHER_SOURCE_ID, SOURCE_URL, HomeFeedbackPreference.NOT_INTERESTED, 100)

        assertEquals(2, repository.getAll().size)
        assertEquals(
            HomeFeedbackPreference.MORE_LIKE_THIS,
            repository.getBySourceEntry(SOURCE_ID, SOURCE_URL)?.preference,
        )
        assertEquals(
            HomeFeedbackPreference.NOT_INTERESTED,
            repository.getBySourceEntry(OTHER_SOURCE_ID, SOURCE_URL)?.preference,
        )
    }

    @Test
    fun defaultStateDoesNotCreateAnEmptyRecord() = runBlocking {
        insertManga(SOURCE_ID, SOURCE_URL)

        assertEquals(
            HomeFeedbackWriteResult.NoChange,
            repository.setPreference(SOURCE_ID, SOURCE_URL, HomeFeedbackPreference.NEUTRAL, 100),
        )
        assertEquals(
            HomeFeedbackWriteResult.NoChange,
            repository.setAlreadyRead(SOURCE_ID, SOURCE_URL, false, 100),
        )
        assertEquals(
            HomeFeedbackWriteResult.NoChange,
            repository.setHidden(SOURCE_ID, SOURCE_URL, false, 100),
        )
        assertTrue(repository.getAll().isEmpty())
    }

    private suspend fun insertManga(sourceId: Long, remoteUrl: String) {
        MangaRepositoryImpl(database).insertNetworkManga(
            listOf(
                Manga.create().copy(
                    source = sourceId,
                    url = remoteUrl,
                    title = "Test manga $sourceId",
                ),
            ),
        )
    }

    private class FakeIncognitoPolicy : HomeFeedbackIncognitoPolicy {
        val incognitoPackages = mutableSetOf<String>()
        val unresolvedSources = mutableSetOf<Long>()

        override suspend fun <T> withIdentity(
            sourceId: Long?,
            block: suspend (HomeFeedbackSourceIdentity) -> T,
        ): T {
            val identity = when {
                sourceId == null || sourceId in unresolvedSources -> HomeFeedbackSourceIdentity.Unknown
                sourceId == LOCAL_SOURCE_ID -> HomeFeedbackSourceIdentity.Local
                else -> HomeFeedbackSourceIdentity.Extension(sourceId, "$PACKAGE_PREFIX$sourceId")
            }
            return block(identity)
        }

        override fun isIncognito(identity: HomeFeedbackSourceIdentity): Boolean {
            return when (identity) {
                HomeFeedbackSourceIdentity.Unknown -> true
                HomeFeedbackSourceIdentity.Local -> false
                is HomeFeedbackSourceIdentity.Extension -> identity.packageName in incognitoPackages
            }
        }
    }

    private companion object {
        const val LOCAL_SOURCE_ID = 0L
        const val SOURCE_ID = 42L
        const val OTHER_SOURCE_ID = 84L
        const val SOURCE_URL = "https://source.example/manga/one"
        const val TARGET_URL = "https://target.example/manga/one"
        const val PACKAGE_PREFIX = "extension."
        const val PACKAGE_NAME = "extension.42"
    }
}
