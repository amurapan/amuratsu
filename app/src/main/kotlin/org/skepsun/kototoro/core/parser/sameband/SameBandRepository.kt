package org.skepsun.kototoro.core.parser.sameband

import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.jsoup.Jsoup
import org.skepsun.kototoro.core.network.ContentHttpClient
import org.skepsun.kototoro.core.parser.ContentRepository
import org.skepsun.kototoro.parsers.InternalParsersApi
import org.skepsun.kototoro.parsers.model.Content
import org.skepsun.kototoro.parsers.model.ContentChapter
import org.skepsun.kototoro.parsers.model.ContentListFilter
import org.skepsun.kototoro.parsers.model.ContentListFilterCapabilities
import org.skepsun.kototoro.parsers.model.ContentListFilterOptions
import org.skepsun.kototoro.parsers.model.ContentPage
import org.skepsun.kototoro.parsers.model.ContentSource
import org.skepsun.kototoro.parsers.model.ContentType
import org.skepsun.kototoro.parsers.model.SortOrder
import org.skepsun.kototoro.parsers.util.await

data object SameBandSource : ContentSource {
    override val name = "AMURATSU_SAMEBAND"
    override val locale = "ru"
    override val contentType = ContentType.VIDEO
}

@OptIn(InternalParsersApi::class)
@Singleton
class SameBandRepository @Inject constructor(
    @ContentHttpClient private val client: OkHttpClient,
) : ContentRepository {
    override val source = SameBandSource
    override val sortOrders = setOf(SortOrder.UPDATED, SortOrder.RELEVANCE)
    override var defaultSortOrder = SortOrder.UPDATED
    override val listPagingMode = ContentRepository.ListPagingMode.PAGE_INDEX
    override val filterCapabilities = ContentListFilterCapabilities(isSearchSupported = true)

    override suspend fun getFilterOptions() = ContentListFilterOptions()

    override suspend fun getList(offset: Int, order: SortOrder?, filter: ContentListFilter?): List<Content> {
        val query = filter?.query.orEmpty().trim()
        val url = if (query.isEmpty()) {
            SITE.resolve(if (offset == 0) "anime/" else "anime/page/${offset + 1}/")!!
        } else {
            if (offset > 0) return emptyList()
            SITE.newBuilder().addPathSegment("index.php")
                .addQueryParameter("do", "search").addQueryParameter("subaction", "search")
                .addQueryParameter("story", query).build()
        }
        return Jsoup.parse(read(url), url.toString()).select("article.shortstory").mapNotNull { card ->
            val link = card.selectFirst("a.image[href]")?.absUrl("href")?.toHttpUrlOrNull()
                ?: return@mapNotNull null
            val id = RELEASE_PATH.matchEntire(link.encodedPath)?.groupValues?.get(1)?.toLongOrNull()
                ?: return@mapNotNull null
            val title = card.selectFirst(".info-title")?.text()?.takeIf(String::isNotBlank)
                ?: return@mapNotNull null
            Content(
                id = RELEASE_ID_BASE + id,
                title = title,
                altTitles = emptySet(),
                url = link.toString(),
                publicUrl = link.toString(),
                rating = -1f,
                contentRating = null,
                coverUrl = card.selectFirst("img[src]")?.absUrl("src"),
                tags = emptySet(),
                state = null,
                authors = emptySet(),
                description = null,
                chapters = null,
                sourceData = YEAR.find(card.selectFirst(".info-original.--opacity")?.text().orEmpty())?.value,
                source = source,
            )
        }.distinctBy { it.id }
    }

    override suspend fun getDetails(manga: Content): Content {
        val url = manga.url.toHttpUrl()
        val document = Jsoup.parse(read(url), url.toString())
        val player = document.select("iframe[src]").firstNotNullOfOrNull { frame ->
            url.resolve(frame.attr("src"))?.takeIf { it.host == SITE.host && it.encodedPath.startsWith("/v/play/") }
        } ?: return manga.copy(chapters = emptyList())
        val publishedFile = PLAYER_FILE.find(read(player))?.groupValues?.get(1)
            ?.let(player::resolve)?.takeIf { it.host == SITE.host }
            ?: return manga.copy(chapters = emptyList())
        val episodes = if (publishedFile.encodedPath.endsWith(".m3u8")) {
            listOf(1f to listOf(publishedFile.toString()))
        } else {
            val playlist = JSONArray(read(publishedFile))
            (0 until playlist.length()).mapNotNull { index ->
                val entry = playlist.optJSONObject(index) ?: return@mapNotNull null
                val label = Jsoup.parse(entry.optString("title")).text()
                val number = EPISODE_NUMBER.find(label)?.groupValues?.get(1)?.replace(',', '.')?.toFloatOrNull()
                    ?.takeIf { it > 0 && it < 10_000 } ?: return@mapNotNull null
                val urls = entry.optString("file").split(QUALITY_SEPARATOR)
                    .mapNotNull { file ->
                        player.resolve(QUALITY_PREFIX.replaceFirst(file.trim(), ""))?.takeIf(HttpUrl::isHls)
                            ?.toString()
                    }.distinct()
                (number to urls).takeIf { urls.isNotEmpty() }
            }
        }
        val workId = manga.id - RELEASE_ID_BASE
        return manga.copy(
            description = document.selectFirst("meta[property=og:description]")?.attr("content"),
            chapters = episodes.map { (number, urls) ->
                ContentChapter(
                    id = CHAPTER_ID_BASE + workId * 1_000_000 + (number * 100).toLong(),
                    title = null,
                    number = number,
                    volume = 0,
                    url = "sameband://episode/$workId/$number",
                    scanlator = null,
                    uploadDate = 0,
                    branch = null,
                    source = source,
                    sourceData = urls.joinToString("\n"),
                )
            }.distinctBy { it.id }.sortedBy { it.number },
        )
    }

    override suspend fun getPages(chapter: ContentChapter, nextChapterUrl: String?): List<ContentPage> =
        chapter.sourceData.orEmpty().lineSequence().mapNotNull { it.toHttpUrlOrNull()?.takeIf(HttpUrl::isHls)?.toString() }
            .mapIndexed { index, url -> ContentPage(chapter.id xor index.toLong(), url, null, source) }.toList()

    override suspend fun getPageUrl(page: ContentPage): String = page.url

    override suspend fun getRelated(seed: Content): List<Content> = emptyList()

    private suspend fun read(url: HttpUrl): String {
        require(url.isHttps && url.host == SITE.host)
        val request = Request.Builder().url(url).build()
        return client.newCall(request).await().use { response ->
            if (!response.isSuccessful) throw IOException("SameBand HTTP ${response.code}")
            response.body?.string() ?: throw IOException("Empty SameBand response")
        }
    }

    private companion object {
        val SITE = "https://sameband.studio/".toHttpUrl()
        val RELEASE_PATH = Regex("""/anime/(\d+)-[^/]+\.html""")
        val PLAYER_FILE = Regex("""\bfile\s*:\s*["']([^"']+)["']""")
        val EPISODE_NUMBER = Regex("""(?i)(?:серия|episode)\s+(\d+(?:[.,]\d+)?)""")
        val QUALITY_SEPARATOR = Regex(""",(?=\s*\[\d+p])""")
        val QUALITY_PREFIX = Regex("""^\[\d+p]""")
        val YEAR = Regex("""\b(?:19|20)\d{2}\b""")
        const val RELEASE_ID_BASE = 7_101_280_000_000L
        const val CHAPTER_ID_BASE = 7_130_000_000_000L
    }
}

private fun HttpUrl.isHls(): Boolean = isHttps && encodedPath.endsWith(".m3u8")
