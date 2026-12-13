package org.skepsun.kototoro.core.parser.anidub

import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.skepsun.kototoro.core.network.ContentHttpClient
import org.skepsun.kototoro.core.parser.ContentRepository
import org.skepsun.kototoro.parsers.InternalParsersApi
import org.skepsun.kototoro.parsers.model.*
import org.skepsun.kototoro.parsers.util.await

data object AniDubSource : ContentSource {
    override val name = "AMURATSU_ANIDUB"
    override val locale = "ru"
    override val contentType = ContentType.VIDEO

    internal fun isPlayer(url: HttpUrl) = url.isHttps && url.host == "player.ladonyvesna2005.info" &&
        url.encodedPath == "/index.php" && url.queryParameter("v")?.matches(Regex("/s[0-9]+/[0-9a-f]+")) == true
}

@Singleton
@OptIn(InternalParsersApi::class)
class AniDubRepository @Inject constructor(@ContentHttpClient private val http: OkHttpClient) : ContentRepository {
    override val source = AniDubSource
    override val sortOrders = setOf(SortOrder.UPDATED, SortOrder.RELEVANCE)
    override var defaultSortOrder = SortOrder.UPDATED
    override val listPagingMode = ContentRepository.ListPagingMode.PAGE_INDEX
    override val filterCapabilities = ContentListFilterCapabilities(isSearchSupported = true)
    override suspend fun getFilterOptions() = ContentListFilterOptions()
    private val site = "https://online.anidub.com/".toHttpUrl()

    override suspend fun getList(offset: Int, order: SortOrder?, filter: ContentListFilter?): List<Content> {
        val query = filter?.query.orEmpty().trim()
        val url = if (query.isEmpty()) site.resolve(if (offset == 0) "/" else "/page/${offset + 1}/")!!
        else site.resolve("/index.php")!!.newBuilder().addQueryParameter("do", "search").addQueryParameter("subaction", "search")
            .addQueryParameter("story", query).addQueryParameter("search_start", (offset + 1).toString()).build()
        return read(url).select(".th-item").mapNotNull { card ->
            val link = card.selectFirst("a.th-in[href]")?.absUrl("href")?.toHttpUrlOrNull()?.takeIf { it.host == site.host } ?: return@mapNotNull null
            val id = link.pathSegments.last().substringBefore('-').toLongOrNull() ?: return@mapNotNull null
            val names = card.selectFirst(".th-title")?.text()?.replace(Regex("""\s*\[[^]]+]\s*$"""), "")?.split(" / ")
                ?.map(String::trim)?.filter(String::isNotEmpty).orEmpty()
            Content(id = 7_107_000_000_000L + id, title = names.firstOrNull() ?: return@mapNotNull null,
                altTitles = names.drop(1).toSet(), url = link.toString(), publicUrl = link.toString(), rating = -1f,
                contentRating = null, coverUrl = card.selectFirst("img[src]")?.absUrl("src"), tags = emptySet(), state = null,
                authors = emptySet(), description = null, chapters = null, source = source,
                sourceData = card.selectFirst(".th-subtitle a[href*=/year/]")?.text())
        }.distinctBy { it.id }
    }

    override suspend fun getDetails(manga: Content): Content {
        val doc = read(manga.url.toHttpUrl())
        val frame = doc.selectFirst("#playeriframe[src]")?.absUrl("src")?.toHttpUrlOrNull()?.takeIf(source::isPlayer)
            ?: return manga.copy(chapters = emptyList())
        val player = read(frame, manga.url)
        val options = player.select("#episode-select option[value]")
        val chapters = options.mapIndexedNotNull { index, option ->
            val episode = frame.newBuilder().setQueryParameter("v", option.attr("value")).build().takeIf(source::isPlayer)
                ?: return@mapIndexedNotNull null
            val label = option.text()
            val number = Regex("""\d+(?:[.,]\d+)?""").find(label)?.value?.replace(',', '.')?.toFloatOrNull() ?: (index + 1).toFloat()
            chapter(episode, number, label)
        }.ifEmpty {
            if (player.selectFirst("video, #player") != null && options.isEmpty()) listOf(chapter(frame, 1f, manga.title)) else emptyList()
        }
        return manga.copy(chapters = chapters.distinctBy { it.id }, description = doc.selectFirst("meta[name=description]")?.attr("content"))
    }

    private fun chapter(url: HttpUrl, number: Float, label: String): ContentChapter {
        val key = java.util.UUID.nameUUIDFromBytes(url.queryParameter("v")!!.toByteArray(Charsets.UTF_8)).mostSignificantBits
        return ContentChapter(id = key and Long.MAX_VALUE, title = label, number = number, volume = 0, url = url.toString(),
            scanlator = "AniDUB", uploadDate = 0, branch = null, source = source)
    }

    private suspend fun read(url: HttpUrl, referer: String? = null): Document {
        require(url.isHttps && (url.host == site.host || source.isPlayer(url)))
        val request = Request.Builder().url(url).apply { if (referer != null) header("Referer", referer) }.build()
        return http.newCall(request).await().use { response ->
            if (!response.isSuccessful) throw IOException("AniDUB HTTP ${response.code}")
            Jsoup.parse(response.body.byteStream(), null, url.toString())
        }
    }

    internal suspend fun checkPlayer(chapter: ContentChapter): Boolean {
        val url = chapter.url.toHttpUrlOrNull()?.takeIf(source::isPlayer) ?: return false
        val doc = read(url, site.toString())
        val options = doc.select("#episode-select option[value]")
        return if (options.isEmpty()) doc.selectFirst("video, #player") != null
            else options.any { it.attr("value") == url.queryParameter("v") }
    }

    override suspend fun getPages(chapter: ContentChapter, nextChapterUrl: String?) = emptyList<ContentPage>()
    override suspend fun getPageUrl(page: ContentPage) = page.url
    override suspend fun getRelated(seed: Content) = emptyList<Content>()
}
