package org.skepsun.kototoro.core.parser.gutenberg

import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.skepsun.kototoro.core.network.ContentHttpClient
import org.skepsun.kototoro.core.parser.ContentRepository
import org.skepsun.kototoro.parsers.InternalParsersApi
import org.skepsun.kototoro.parsers.model.*
import org.skepsun.kototoro.parsers.util.await

data object GutenbergSource : ContentSource {
    override val name = "AMURATSU_GUTENBERG"
    override val locale = ""
    override val contentType = ContentType.NOVEL

    fun editionId(url: String?): Long? = url?.toHttpUrlOrNull()?.takeIf {
        it.isHttps && it.host == "www.gutenberg.org" && it.pathSegments.size == 2 && it.pathSegments.first() == "ebooks"
    }?.pathSegments?.last()?.toLongOrNull()?.takeIf { it in 1..99999999L }
}

@Singleton
@OptIn(InternalParsersApi::class)
class GutenbergRepository @Inject constructor(@ContentHttpClient private val http: OkHttpClient) : ContentRepository {
    override val source = GutenbergSource
    override val sortOrders = setOf(SortOrder.POPULARITY, SortOrder.RELEVANCE)
    override var defaultSortOrder = SortOrder.POPULARITY
    override val filterCapabilities = ContentListFilterCapabilities(isSearchSupported = true)
    override val listPagingMode = ContentRepository.ListPagingMode.PAGE_INDEX
    override suspend fun getFilterOptions() = ContentListFilterOptions()
    private val lock = Mutex()
    private var lastDocument: Pair<String, List<BookSection>>? = null

    override suspend fun getList(offset: Int, order: SortOrder?, filter: ContentListFilter?): List<Content> {
        val url = "https://gutendex.com/books/".toHttpUrl().newBuilder().addQueryParameter("page", (offset + 1).toString())
            .addQueryParameter("mime_type", "text/html")
        filter?.query?.trim()?.takeIf(String::isNotEmpty)?.let { url.addQueryParameter("search", it) }
        val rows = JSONObject(read(url.build().toString())).getJSONArray("results")
        return (0 until rows.length()).mapNotNull { book(rows.getJSONObject(it)) }
    }

    suspend fun edition(id: Long): Content? = book(JSONObject(read("https://gutendex.com/books/$id/")))?.let { getDetails(it) }

    private fun book(row: JSONObject): Content? {
        val id = row.getLong("id")
        val formats = row.optJSONObject("formats") ?: return null
        val html = formats.optString("text/html").toHttpUrlOrNull()?.takeIf { it.isHttps && it.host == "www.gutenberg.org" } ?: return null
        if (row.optString("media_type") != "Text") return null
        val authors = row.optJSONArray("authors")
        val url = "https://www.gutenberg.org/ebooks/$id"
        return Content(id = BOOK_BASE + id, title = row.getString("title"), altTitles = emptySet(), url = url, publicUrl = url,
            rating = -1f, contentRating = null, coverUrl = formats.optString("image/jpeg").ifBlank { null },
            tags = emptySet(), state = null, authors = (0 until (authors?.length() ?: 0)).mapNotNull { authors?.optJSONObject(it)?.optString("name") }.toSet(),
            description = row.optJSONArray("summaries")?.optString(0), chapters = null, sourceData = html.toString(), source = source)
    }

    override suspend fun getDetails(manga: Content): Content {
        val id = requireNotNull(source.editionId(manga.url))
        val html = manga.sourceData ?: return edition(id) ?: manga.copy(chapters = emptyList())
        return manga.copy(chapters = sections(html).mapIndexed { index, section ->
            ContentChapter(id = CHAPTER_BASE + id * 100000L + index, title = section.title, number = (index + 1).toFloat(),
                volume = 0, url = "${manga.url}#section-$index", scanlator = null, uploadDate = 0, branch = null, source = source, sourceData = html)
        })
    }

    private suspend fun sections(url: String): List<BookSection> = lock.withLock {
        lastDocument?.takeIf { it.first == url }?.second ?: splitBook(read(url), url).also { lastDocument = url to it }
    }

    override suspend fun getChapterContent(chapter: ContentChapter, nextChapterUrl: String?): NovelChapterContent? {
        val index = chapter.url.substringAfterLast("#section-").toIntOrNull() ?: return null
        val html = chapter.sourceData ?: source.editionId(chapter.url)?.let { edition(it)?.sourceData } ?: return null
        return sections(html).getOrNull(index)?.let { NovelChapterContent(it.html, it.images.map { url -> NovelChapterContent.NovelImage(url) }) }
    }

    override suspend fun getPages(chapter: ContentChapter, nextChapterUrl: String?) = emptyList<ContentPage>()
    override suspend fun getPageUrl(page: ContentPage) = page.url
    override suspend fun getRelated(seed: Content) = emptyList<Content>()

    private suspend fun read(url: String): String {
        val address = url.toHttpUrl()
        require(address.isHttps && address.host in setOf("www.gutenberg.org", "gutendex.com"))
        return http.newCall(Request.Builder().url(address).build()).await().use { response ->
            if (!response.isSuccessful) throw IOException("Gutenberg HTTP ${response.code}")
            val body = response.body
            if (body.source().request(12L * 1024 * 1024 + 1)) throw IOException("Book exceeds 12 MiB")
            body.string()
        }
    }

    private companion object {
        const val BOOK_BASE = 7_108_000_000_000L
        const val CHAPTER_BASE = 71_080_000_000_000L
    }
}

internal data class BookSection(val title: String?, val html: String, val images: List<String>)

internal fun splitBook(html: String, url: String): List<BookSection> {
    val body = Jsoup.parse(html, url).body()
    body.select("script, style, nav, #pg-header, #pg-footer").remove()
    body.select("img[src]").forEach { it.attr("src", it.absUrl("src")) }
    val result = mutableListOf<BookSection>()
    val fragment = Element("div")
    fun flush() {
        if (fragment.hasText()) result += BookSection(fragment.selectFirst("h1,h2,h3")?.text()?.take(200),
            fragment.html(), fragment.select("img[src]").map { it.attr("src") }.filter { it.startsWith("https://") }.distinct())
        fragment.empty()
    }
    fun append(element: Element) {
        when {
            element.hasClass("chapter") -> { flush(); fragment.appendChild(element.clone()); flush() }
            element.selectFirst(".chapter") != null -> element.childNodes().forEach { node ->
                if (node is Element) append(node) else fragment.appendChild(node.clone())
            }
            else -> fragment.appendChild(element.clone())
        }
    }
    append(body)
    flush()
    return result
}
