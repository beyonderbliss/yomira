package tachiyomi.domain.source.service

import io.kotest.matchers.shouldBe
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class IncognitoWriteCoordinatorTest {

    @Test
    fun `feedback that acquires first commits before Incognito toggle`() = runTest {
        val coordinator = IncognitoWriteCoordinator()
        val feedbackEntered = CompletableDeferred<Unit>()
        val allowFeedbackCommit = CompletableDeferred<Unit>()
        val events = mutableListOf<String>()

        val feedback = launch {
            coordinator.withLock {
                events += "feedback-start"
                feedbackEntered.complete(Unit)
                allowFeedbackCommit.await()
                events += "feedback-commit"
            }
        }
        feedbackEntered.await()
        val toggle = launch {
            coordinator.withLock { events += "incognito-enabled" }
        }

        runCurrent()
        events shouldBe listOf("feedback-start")
        allowFeedbackCommit.complete(Unit)
        feedback.join()
        toggle.join()
        events shouldBe listOf("feedback-start", "feedback-commit", "incognito-enabled")
    }

    @Test
    fun `Incognito toggle that acquires first blocks feedback until active state is visible`() = runTest {
        val coordinator = IncognitoWriteCoordinator()
        val toggleEntered = CompletableDeferred<Unit>()
        val allowToggleCommit = CompletableDeferred<Unit>()
        var incognitoEnabled = false
        var feedbackAllowed: Boolean? = null

        val toggle = launch {
            coordinator.withLock {
                toggleEntered.complete(Unit)
                allowToggleCommit.await()
                incognitoEnabled = true
            }
        }
        toggleEntered.await()
        val feedback = async {
            coordinator.withLock { feedbackAllowed = !incognitoEnabled }
        }

        runCurrent()
        feedback.isCompleted shouldBe false
        allowToggleCommit.complete(Unit)
        toggle.join()
        feedback.await()
        feedbackAllowed shouldBe false
    }
}
