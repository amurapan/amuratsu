package org.skepsun.kototoro.core.parser.animevost

import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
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

data object AnimeVostSource : ContentSource {
    override val name = "AMURATSU_ANIMEVOST"
    override val locale = "ru"
    override val contentType = ContentType.VIDEO
}

@OptIn(InternalParsersApi::class)
@Singleton
class AnimeVostRepository @Inject constructor(
    @ContentHttpClient private val client: OkHttpClient,
) : ContentRepository {
    override val source = AnimeVostSource
    override val sortOrders = setOf(SortOrder.UPDATED, SortOrder.RELEVANCE)
    override var defaultSortOrder = SortOrder.UPDATED
    override val listPagingMode = ContentRepository.ListPagingMode.PAGE_INDEX
    override val filterCapabilities = ContentListFilterCapabilities(isSearchSupported = true)

    private val playlists = ConcurrentHashMap<Long, CachedPlaylist>()

    override suspend fun getFilterOptions() = ContentListFilterOptions()

    override suspend fun getList(offset: Int, order: SortOrder?, filter: ContentListFilter?): List<Content> {
        val query = filter?.query.orEmpty().trim()
        val request = if (query.isBlank()) {
            Request.Builder().url(API.newBuilder().addPathSegment("last")
                .addQueryParameter("page", (offset + 1).toString()).addQueryParameter("quantity", "20").build()).build()
        } else {
            if (offset > 0) return emptyList()
            post("search", "name", query)
        }
        return JSONObject(request.readText()).getJSONArray("data").objects().mapNotNull { it.toContent() }
    }

    override suspend fun getDetails(manga: Content): Content {
        val workId = manga.id - ID_BASE
        val info = JSONObject(post("info", "id", workId.toString()).readText())
            .getJSONArray("data").objects().firstOrNull()?.toContent() ?: manga
        val episodes = playlist(workId, refresh = false)
        return info.copy(
            chapters = episodes.mapNotNull { episode ->
                val label = episode.optString("name").trim()
                val number = EPISODE_NUMBER.find(label)?.value?.replace(',', '.')?.toFloatOrNull()
                    ?.takeIf { it > 0 && it < 10_000 } ?: return@mapNotNull null
                ContentChapter(
                    id = CHAPTER_BASE + workId * 1_000_000 + (number * 100).toLong(),
                    title = null,
                    number = number,
                    volume = 0,
                    url = "$RELEASE_URL$workId/$label",
                    scanlator = null,
                    uploadDate = 0,
                    branch = null,
                    source = source,
                )
            }.distinctBy { it.id }.sortedBy { it.number },
        )
    }

    override suspend fun getPages(chapter: ContentChapter, nextChapterUrl: String?): List<ContentPage> {
        val locator = chapter.url.removePrefix(RELEASE_URL).split('/', limit = 2)
        val workId = locator.first().toLongOrNull() ?: return emptyList()
        val label = locator.getOrNull(1) ?: return emptyList()
        return playlist(workId, refresh = false)
            .firstOrNull { it.optString("name").trim() == label }?.streamUrls().orEmpty()
            .mapIndexed { index, url -> ContentPage(chapter.id xor index.toLong(), url, null, source) }
    }

    override suspend fun getPageUrl(page: ContentPage): String = page.url

    override suspend fun getRelated(seed: Content): List<Content> = emptyList()

    private suspend fun playlist(id: Long, refresh: Boolean): List<JSONObject> {
        val now = System.currentTimeMillis()
        if (!refresh) playlists[id]?.takeIf { now - it.time < CACHE_DURATION }?.let { return it.episodes }
        val episodes = JSONArray(post("playlist", "id", id.toString()).readText()).objects()
            .filter { it.streamUrls().isNotEmpty() }
        if (playlists.size >= 32) playlists.entries.minByOrNull { it.value.time }?.let {
            playlists.remove(it.key, it.value)
        }
        playlists[id] = CachedPlaylist(now, episodes)
        return episodes
    }

    private fun JSONObject.streamUrls(): List<String> = listOf("hd", "std")
        .mapNotNull { optString(it).toHttpUrlOrNull()?.newBuilder()?.scheme("https")?.build()?.toString() }
        .distinct()

    private fun JSONObject.toContent(): Content? {
        if (optString("genre").contains("хентай", ignoreCase = true)) return null
        val id = optLong("id").takeIf { it > 0 } ?: return null
        val names = optString("title").replace(EPISODE_RANGE, "").split(" / ").map(String::trim).filter(String::isNotEmpty)
        val title = names.firstOrNull() ?: return null
        return Content(
            id = ID_BASE + id,
            title = title,
            altTitles = names.drop(1).toSet(),
            url = "$RELEASE_URL$id",
            publicUrl = "https://animevost.org/index.php?newsid=$id",
            rating = -1f,
            contentRating = null,
            coverUrl = optString("urlImagePreview").takeIf { it.startsWith("https://") },
            tags = emptySet(),
            state = null,
            authors = emptySet(),
            description = optString("description").takeIf(String::isNotBlank),
            chapters = null,
            sourceData = optString("year").takeIf(String::isNotBlank),
            source = source,
        )
    }

    private fun post(path: String, field: String, value: String): Request =
        Request.Builder().url(API.newBuilder().addPathSegment(path).build())
            .post(FormBody.Builder().add(field, value).build()).build()

    private suspend fun Request.readText(): String = client.newCall(this).await().use {
        if (!it.isSuccessful) throw IOException("AnimeVost HTTP ${it.code}")
        it.body?.string() ?: throw IOException("Empty AnimeVost response")
    }

    private fun JSONArray.objects() = (0 until length()).mapNotNull(::optJSONObject)

    private data class CachedPlaylist(val time: Long, val episodes: List<JSONObject>)

    private companion object {
        val API = "https://api.animevost.org/v1/".toHttpUrl()
        val EPISODE_RANGE = Regex("""\s*\[[^\]]*\]\s*$""")
        val EPISODE_NUMBER = Regex("""^\d+(?:[.,]\d+)?""")
        const val RELEASE_URL = "animevost://release/"
        const val ID_BASE = 7_101_270_000_000L
        const val CHAPTER_BASE = 7_120_000_000_000L
        const val CACHE_DURATION = 5 * 60 * 1000L
    }
}
