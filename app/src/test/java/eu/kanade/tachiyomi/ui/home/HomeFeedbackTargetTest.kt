package eu.kanade.tachiyomi.ui.home

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import tachiyomi.domain.manga.model.Manga

class HomeFeedbackTargetTest {

    @Test
    fun `target uses exact source entry identity instead of local manga id`() {
        val manga = Manga.create().copy(
            id = 987L,
            source = 42L,
            url = "/manga/example",
        )

        assertEquals(
            HomeFeedbackTarget(sourceId = 42L, remoteUrl = "/manga/example"),
            manga.toHomeFeedbackTarget(),
        )
    }
}
