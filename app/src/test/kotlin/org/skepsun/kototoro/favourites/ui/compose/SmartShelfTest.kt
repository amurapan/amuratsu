package org.skepsun.kototoro.favourites.ui.compose

import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.skepsun.kototoro.favourites.domain.library.FavouriteCardRow
import org.skepsun.kototoro.parsers.model.ContentState
import org.skepsun.kototoro.parsers.model.ContentType
import org.skepsun.kototoro.search.discovery.DiscoveryFormat

class SmartShelfTest {
    @Test
    fun `remaining episodes and audio must both be known`() {
        val show = mockk<FavouriteCardRow> {
            every { cinemaKind } returns null
            every { sourceName } returns "AMURATSU_INDEX_ANIME"
            every { contentType } returns ContentType.VIDEO
            every { publicationState } returns ContentState.FINISHED
            every { progressPercent } returns 0.7f
            every { progressTotalChapters } returns 10
        }
        val rule = SmartShelf("My shows", DiscoveryFormat.ANIME, 3, true, "ru")
        assertTrue(rule.accepts(show) { _, lang -> lang == "ru" })
        assertFalse(rule.accepts(show) { _, _ -> false })
        assertFalse(rule.copy(remaining = 2).accepts(show) { _, _ -> true })
        every { show.progressTotalChapters } returns null
        assertFalse(rule.accepts(show) { _, _ -> true })
    }
}
