package org.skepsun.kototoro.search.discovery

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.skepsun.kototoro.search.ui.compose.CatalogLimits
import org.skepsun.kototoro.video.ui.at
import org.skepsun.kototoro.video.ui.parseDialogue

class DiscoveryFormatsTest {
    @Test
    fun `fanfiction search preserves the pairing and excludes requested tags`() {
        val url = FanfictionFilter("A & B", "A/B", "war, unhappy ending", "ru", "1000-5000", true).url()
        assertEquals("A & B", url.queryParameter("work_search[fandom_names]"))
        assertEquals("A/B", url.queryParameter("work_search[relationship_names]"))
        assertEquals("-\"war\" -\"unhappy ending\"", url.queryParameter("work_search[query]"))
        assertEquals("T", url.queryParameter("work_search[complete]"))
        val works = parseFanfictionPage("""<ol class="work index"><li class="work blurb"><h4 class="heading">
            <a href="/works/123">First snow</a> by <a rel="author">N</a></h4><dl><dd class="words">1,234</dd>
            <dd class="language" lang="ru">Русский</dd><dd class="chapters">2/2</dd></dl></li></ol>""")
        val title = works.single()
        assertEquals(1234, title.words)
        assertEquals("https://archiveofourown.org/works/123", title.url)
        assertTrue(CatalogLimits(minutes = 13, text = "ru").accepts(title, 100))
        assertFalse(CatalogLimits(minutes = 12).accepts(title, 100))
        assertFalse(CatalogLimits(minutes = 13).accepts(title, null))
        assertThrows(java.io.IOException::class.java) { parseFanfictionPage("<html>Too many requests</html>") }
    }

    @Test
    fun `both subtitle formats preserve gaps and line boundaries`() {
        val track = parseDialogue("\uFEFFWEBVTT\r\n\r\n00:00:01.500 --> 00:00:03.000 align:start\r\n<i>Hello</i>\r\nthere\r\n\r\n2\n00:00:04,000 --> 00:00:05,500\nBye")
        assertEquals("Hello\nthere", track.at(1500)?.text)
        assertNull(track.at(3000))
        assertNull(track.at(0))
        assertEquals("Bye", track.at(4200)?.text)
        assertNull(track.at(5500))
    }

    @Test
    fun `adaptation continuation is specific to a known season`() {
        val anime = DiscoveryTitle(DiscoveryFormat.ANIME, "Bookworm", trackingId = 40815)
        assertEquals(Continuation(12, 2, 3), anime.continuation())
        assertNull(anime.copy(trackingId = 1).continuation())
        assertNull(anime.copy(format = DiscoveryFormat.MANGA).continuation())
    }
}
