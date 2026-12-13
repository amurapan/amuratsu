package org.skepsun.kototoro.core.parser

import kotlinx.coroutines.test.runTest
import org.skepsun.kototoro.video.player.audioLanguageKey
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.jsoup.Jsoup
import org.skepsun.kototoro.core.parser.anidub.AniDubRepository
import org.skepsun.kototoro.core.parser.kakuyomu.KakuyomuRepository
import org.skepsun.kototoro.core.parser.gutenberg.GutenbergSource
import org.skepsun.kototoro.core.parser.gutenberg.splitBook
import org.skepsun.kototoro.parsers.model.ContentListFilter

class CatalogEditionsTest {
    @Test
    fun `nested Gutenberg chapters preserve front and end matter and illustration URLs`() {
        val html = """<section><p>Foreword</p><div class="chapter"><h2>One</h2><p>Story</p>
            <img src="fig/one.jpg"></div><div class="chapter"><h2>Two</h2><p>Fin</p></div>
            <p>Afterword</p></section>"""
        val sections = splitBook(html, "https://www.gutenberg.org/files/11/book.html")
        assertEquals(listOf("Foreword", "One Story", "Two Fin", "Afterword"), sections.map { Jsoup.parse(it.html).text() })
        assertEquals(listOf("https://www.gutenberg.org/files/11/fig/one.jpg"), sections[1].images)
        assertEquals(11L, GutenbergSource.editionId("https://www.gutenberg.org/ebooks/11#section-1"))
        assertNull(GutenbergSource.editionId("https://example.org/ebooks/11"))
        assertTrue(splitBook("<body><nav>Menu</nav></body>", "https://www.gutenberg.org").isEmpty())
    }

    @Test
    fun `audio preference accepts container and user language tags`() {
        assertEquals("ru", audioLanguageKey("rus"))
        assertEquals("ru", audioLanguageKey("ru-RU"))
        assertEquals("en", audioLanguageKey("eng"))
        assertEquals("en", audioLanguageKey("English"))
        assertNull(audioLanguageKey("und"))
    }

    @Test
    fun `Kakuyomu keeps public chapters of the selected work in reading order`() = runTest {
        val workId = "11054822666709953923"
        val episode = "/works/$workId/episodes/11"
        val state = """<script id="__NEXT_DATA__" type="application/json">{"props":{"pageProps":{"__APOLLO_STATE__":{
            "Work:$workId":{"title":"Novel","publicEpisodeCount":2},
            "Episode:11":{"title":"First"},"Episode:22":{"title":"Second"}
        }}}}</script>"""
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            val body = when (request.url.encodedPath) {
                "/rankings/all/weekly" -> """$state<a href="/works/$workId">Novel</a>"""
                "/works/$workId" -> """$state<a href="$episode">Start</a><a href="$episode">First</a>
                    <a href="/works/999/episodes/100">Other work</a><a href="/works/$workId/episodes/22">Second</a>"""
                episode -> """<div class="widget-episodeBody"><p>Beginning of the story</p></div>"""
                else -> error("Unexpected URL ${request.url}")
            }
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(body.toResponseBody("text/html".toMediaType())).build()
        }.build()
        val repo = KakuyomuRepository(http)
        val card = repo.getList(0, null, null).single()
        val chapters = repo.getDetails(card).chapters.orEmpty()
        assertEquals(listOf("First", "Second"), chapters.map { it.title })
        assertTrue(repo.getChapterContent(chapters.first())!!.html.contains("Beginning of the story"))
    }

    @Test
    fun `AniDUB opens the chosen episode and keeps the localized and original names`() = runTest {
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            val body = when (request.url.host to request.url.encodedPath) {
                "online.anidub.com" to "/index.php" -> """<div class="th-item"><a class="th-in" href="/123-title.html">
                    <div class="th-title">Название / Title [02 из 02]</div></a><div class="th-subtitle">
                    <a href="/xfsearch/year/2020/">2020</a></div></div>"""
                "online.anidub.com" to "/123-title.html" -> """<iframe id="playeriframe"
                    src="https://player.ladonyvesna2005.info/index.php?v=/s1/abc&amp;playlist"></iframe>"""
                "player.ladonyvesna2005.info" to "/index.php" -> """<select id="episode-select">
                    <option value="/s1/abc">1 серия</option><option value="/s2/def">2 серия</option></select>"""
                else -> error("Unexpected URL ${request.url}")
            }
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(body.toResponseBody("text/html".toMediaType())).build()
        }.build()
        val repo = AniDubRepository(http)
        val card = repo.getList(0, null, ContentListFilter(query = "Title")).single()
        assertEquals("Название", card.title)
        assertEquals(setOf("Title"), card.altTitles)
        assertEquals("2020", card.sourceData)
        val chapters = repo.getDetails(card).chapters.orEmpty()
        assertEquals(listOf(1f, 2f), chapters.map { it.number })
        assertNotEquals(chapters[0].id, chapters[1].id)
        assertEquals("/s2/def", chapters.last().url.toHttpUrl().queryParameter("v"))
    }
}
