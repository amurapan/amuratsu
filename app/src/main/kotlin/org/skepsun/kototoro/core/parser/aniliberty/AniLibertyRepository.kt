package org.skepsun.kototoro.core.parser.aniliberty

import java.io.IOException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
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

data object AniLibertySource : ContentSource {
    override val name = "AMURATSU_ANILIBERTY"
    override val locale = "ru"
    override val contentType = ContentType.VIDEO
}

@OptIn(InternalParsersApi::class)
@Singleton
class AniLibertyRepository @Inject constructor(
    @ContentHttpClient private val client: OkHttpClient,
) : ContentRepository {

    override val source = AniLibertySource
    override val sortOrders = setOf(SortOrder.UPDATED, SortOrder.RELEVANCE)
    override var defaultSortOrder = SortOrder.UPDATED
    override val listPagingMode = ContentRepository.ListPagingMode.PAGE_INDEX
    override val filterCapabilities = ContentListFilterCapabilities(isSearchSupported = true)

    private val releaseCache = ConcurrentHashMap<Long, CachedRelease>()

    override suspend fun getFilterOptions() = ContentListFilterOptions()

    override suspend fun getList(offset: Int, order: SortOrder?, filter: ContentListFilter?): List<Content> {
        val query = filter?.query.orEmpty().trim()
        val entries = if (query.isEmpty()) {
            JSONObject(request("anime/catalog/releases", "page" to (offset + 1).toString(), "limit" to "20"))
                .getJSONArray("data")
        } else {
            if (offset > 0) return emptyList()
            search(query)
        }
        return entries.objects().mapNotNull { it.toContent() }.toList()
    }

    suspend fun findRelease(shikimoriId: Long, titles: List<String>): Content? {
        for (title in titles.distinct().take(3)) {
            val result = search(title).objects().firstOrNull {
                it.optJSONObject("shikimori")?.optLong("id") == shikimoriId
            }?.toContent() ?: continue
            return getDetails(result).takeIf { !it.chapters.isNullOrEmpty() }
        }
        return null
    }

    override suspend fun getDetails(manga: Content): Content =
        getDetails(manga, ContentRepository.DetailsFetchMode.ALLOW_CACHE)

    override suspend fun getDetails(manga: Content, fetchMode: ContentRepository.DetailsFetchMode): Content =
        release(manga.id - ID_BASE, fetchMode != ContentRepository.DetailsFetchMode.ALLOW_CACHE)
            .toContent(includeEpisodes = true) ?: throw IOException("AniLiberty release is unavailable")

    override suspend fun getPages(chapter: ContentChapter, nextChapterUrl: String?): List<ContentPage> {
        val locator = chapter.url.removePrefix(RELEASE_URL).split('/', limit = 2)
        val releaseId = locator.first().toLongOrNull() ?: return emptyList()
        val episodeId = locator.getOrNull(1) ?: return emptyList()
        // Stream URLs are supplied by the provider, including the region and advertising parameters.
        val episode = release(releaseId).optJSONArray("episodes")?.objects()
            ?.firstOrNull { it.optString("id") == episodeId } ?: return emptyList()
        return listOf("hls_720", "hls_480", "hls_1080")
            .mapNotNull { episode.text(it)?.takeIf { url -> url.startsWith("https://") } }
            .distinct()
            .mapIndexed { index, url -> ContentPage(chapter.id xor index.toLong(), url, null, source) }
    }

    override suspend fun getPageUrl(page: ContentPage): String = page.url

    override suspend fun getRelated(seed: Content): List<Content> = emptyList()

    private suspend fun search(query: String): JSONArray =
        JSONArray(request("app/search/releases", "query" to query))

    private suspend fun release(id: Long, refresh: Boolean = false): JSONObject {
        require(id > 0)
        val now = System.currentTimeMillis()
        if (!refresh) releaseCache[id]?.takeIf { now - it.savedAt < CACHE_DURATION }?.let { return it.value }
        val value = JSONObject(request("anime/releases/$id"))
        if (releaseCache.size >= 32) releaseCache.entries.minByOrNull { it.value.savedAt }?.let {
            releaseCache.remove(it.key, it.value)
        }
        releaseCache[id] = CachedRelease(now, value)
        return value
    }

    private suspend fun request(path: String, vararg params: Pair<String, String>): String {
        val url = API.newBuilder().addPathSegments(path)
        params.forEach { (name, value) -> url.addQueryParameter(name, value) }
        return client.newCall(Request.Builder().url(url.build()).build()).await().use { response ->
            if (!response.isSuccessful) throw IOException("AniLiberty HTTP ${response.code}")
            response.body?.string() ?: throw IOException("Empty AniLiberty response")
        }
    }

    private fun JSONObject.toContent(includeEpisodes: Boolean = false): Content? {
        if (optBoolean("is_adult")) return null
        val releaseId = optLong("id").takeIf { it > 0 } ?: return null
        val names = optJSONObject("name") ?: return null
        val title = names.text("main") ?: return null
        val poster = optJSONObject("poster")?.text("src")
        return Content(
            id = ID_BASE + releaseId,
            title = title,
            altTitles = listOfNotNull(names.text("english"), names.text("alternative")).toSet(),
            url = "$RELEASE_URL$releaseId",
            publicUrl = "$SITE/anime/releases/release/${text("alias") ?: releaseId}",
            rating = -1f,
            contentRating = null,
            coverUrl = poster?.let { SITE.toHttpUrl().resolve(it)?.toString() },
            tags = emptySet(),
            state = null,
            authors = emptySet(),
            description = text("description"),
            chapters = if (includeEpisodes) optJSONArray("episodes")?.objects()?.mapNotNull { episode ->
                val episodeId = episode.text("id") ?: return@mapNotNull null
                val uuid = runCatching { UUID.fromString(episodeId) }.getOrNull() ?: return@mapNotNull null
                val number = episode.optDouble("ordinal")
                if (!number.isFinite() || number <= 0) return@mapNotNull null
                if (listOf("hls_720", "hls_480", "hls_1080").none { episode.text(it)?.startsWith("https://") == true }) {
                    return@mapNotNull null
                }
                ContentChapter(
                    id = (uuid.mostSignificantBits xor uuid.leastSignificantBits) and Long.MAX_VALUE,
                    title = episode.text("name"),
                    number = number.toFloat(),
                    volume = 0,
                    url = "$RELEASE_URL$releaseId/$episodeId",
                    scanlator = null,
                    uploadDate = 0,
                    branch = null,
                    source = source,
                )
            }?.sortedBy { it.number }?.toList().orEmpty() else null,
            sourceData = optInt("year").takeIf { it > 0 }?.toString(),
            source = source,
        )
    }

    private fun JSONArray.objects() = (0 until length()).asSequence().mapNotNull(::optJSONObject)

    private fun JSONObject.text(key: String) = if (isNull(key)) null else optString(key).takeIf(String::isNotBlank)

    private data class CachedRelease(val savedAt: Long, val value: JSONObject)

    private companion object {
        const val SITE = "https://aniliberty.top"
        val API = "$SITE/api/v1/".toHttpUrl()
        const val RELEASE_URL = "aniliberty://release/"
        const val ID_BASE = 7_101_260_000_000L
        const val CACHE_DURATION = 5 * 60 * 1000L
    }
}
