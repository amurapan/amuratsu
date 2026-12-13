package org.skepsun.kototoro.core.parser.kakuyomu

import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.skepsun.kototoro.core.network.ContentHttpClient
import org.skepsun.kototoro.core.parser.ContentRepository
import org.skepsun.kototoro.parsers.InternalParsersApi
import org.skepsun.kototoro.parsers.model.*
import org.skepsun.kototoro.parsers.util.await

data object KakuyomuSource : ContentSource {
    override val name = "AMURATSU_KAKUYOMU"
    override val locale = "ja"
    override val contentType = ContentType.NOVEL
}

@Singleton
@OptIn(InternalParsersApi::class)
class KakuyomuRepository @Inject constructor(@ContentHttpClient private val http: OkHttpClient) : ContentRepository {
    override val source = KakuyomuSource
    override val sortOrders = setOf(SortOrder.POPULARITY, SortOrder.RELEVANCE)
    override var defaultSortOrder = SortOrder.POPULARITY
    override val listPagingMode = ContentRepository.ListPagingMode.PAGE_INDEX
    override val filterCapabilities = ContentListFilterCapabilities(isSearchSupported = true)
    override suspend fun getFilterOptions() = ContentListFilterOptions()
    private val site = "https://kakuyomu.jp/".toHttpUrl()

    override suspend fun getList(offset: Int, order: SortOrder?, filter: ContentListFilter?): List<Content> {
        val query = filter?.query.orEmpty().trim()
        val url = if (query.isEmpty()) site.resolve("/rankings/all/weekly")!! else site.resolve("/search")!!
        val builder = url.newBuilder().addQueryParameter("page", (offset + 1).toString())
        if (query.isNotBlank()) builder.addQueryParameter("q", query)
        val doc = read(builder.build())
        val state = state(doc)
        return doc.select("a[href^=/works/]").asSequence().map { it.attr("href") }
            .filter { it.matches(Regex("/works/[0-9]+")) }.distinct().mapNotNull { path ->
                val row = state.optJSONObject("Work:" + path.substringAfterLast('/')) ?: return@mapNotNull null
                if (row.optBoolean("isSexual") || row.optInt("publicEpisodeCount") <= 0) return@mapNotNull null
                val link = site.resolve(path)!!.toString()
                val author = row.optJSONObject("author")?.optString("__ref")?.let { state.optJSONObject(it)?.optString("activityName") }
                Content(id = key(link), title = row.getString("title"), altTitles = setOfNotNull(row.optString("alternateTitle").takeUnless { it.isBlank() || it == "null" }),
                    url = link, publicUrl = link, rating = -1f, contentRating = null, coverUrl = null, tags = emptySet(),
                    state = null, authors = setOfNotNull(author), description = row.optString("introduction"), chapters = null, source = source)
            }.toList()
    }

    override suspend fun getDetails(manga: Content): Content {
        val url = manga.url.toHttpUrl()
        val doc = read(url)
        val state = state(doc)
        val episodes = doc.select("a[href]").map { it.attr("href") }.filter {
            it.startsWith("${url.encodedPath}/episodes/") && it.substringAfterLast('/').matches(Regex("[0-9]+"))
        }.distinct().mapIndexedNotNull { index, path ->
            val episode = state.optJSONObject("Episode:" + path.substringAfterLast('/')) ?: return@mapIndexedNotNull null
            val link = site.resolve(path)!!.toString()
            ContentChapter(id = key(link), title = episode.getString("title"), number = (index + 1).toFloat(), volume = 0,
                url = link, scanlator = null, uploadDate = 0, branch = null, source = source)
        }
        return manga.copy(chapters = episodes)
    }

    override suspend fun getChapterContent(chapter: ContentChapter, nextChapterUrl: String?): NovelChapterContent? =
        read(chapter.url.toHttpUrl()).selectFirst(".widget-episodeBody")?.takeIf { it.hasText() }?.let { NovelChapterContent(it.html()) }

    private fun state(doc: Document) = JSONObject(doc.getElementById("__NEXT_DATA__")?.data() ?: throw IOException("Missing Kakuyomu catalogue"))
        .getJSONObject("props").getJSONObject("pageProps").getJSONObject("__APOLLO_STATE__")

    private fun key(link: String) = UUID.nameUUIDFromBytes(link.toByteArray(Charsets.UTF_8)).mostSignificantBits and Long.MAX_VALUE

    private suspend fun read(url: HttpUrl): Document {
        require(url.isHttps && url.host == site.host)
        return http.newCall(Request.Builder().url(url).build()).await().use { response ->
            if (!response.isSuccessful) throw IOException("Kakuyomu HTTP ${response.code}")
            Jsoup.parse(response.body.byteStream(), null, url.toString())
        }
    }

    override suspend fun getPages(chapter: ContentChapter, nextChapterUrl: String?) = emptyList<ContentPage>()
    override suspend fun getPageUrl(page: ContentPage) = page.url
    override suspend fun getRelated(seed: Content) = emptyList<Content>()
}
