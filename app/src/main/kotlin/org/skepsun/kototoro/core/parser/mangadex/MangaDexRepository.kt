package org.skepsun.kototoro.core.parser.mangadex

import java.io.IOException
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.skepsun.kototoro.BuildConfig
import org.skepsun.kototoro.core.network.ContentHttpClient
import org.skepsun.kototoro.core.parser.ContentRepository
import org.skepsun.kototoro.core.prefs.AppSettings
import org.skepsun.kototoro.parsers.InternalParsersApi
import org.skepsun.kototoro.parsers.model.Content
import org.skepsun.kototoro.parsers.model.ContentChapter
import org.skepsun.kototoro.parsers.model.ContentListFilter
import org.skepsun.kototoro.parsers.model.ContentListFilterCapabilities
import org.skepsun.kototoro.parsers.model.ContentListFilterOptions
import org.skepsun.kototoro.parsers.model.ContentPage
import org.skepsun.kototoro.parsers.model.ContentRating
import org.skepsun.kototoro.parsers.model.ContentSource
import org.skepsun.kototoro.parsers.model.ContentType
import org.skepsun.kototoro.parsers.model.SortOrder
import org.skepsun.kototoro.parsers.util.await

data object MangaDexSource : ContentSource {
    override val name = "AMURATSU_MANGADEX"
    override val locale = ""
    override val contentType = ContentType.MANGA
}

@OptIn(InternalParsersApi::class)
@Singleton
class MangaDexRepository @Inject constructor(
    @ContentHttpClient private val client: OkHttpClient,
    private val settings: AppSettings,
) : ContentRepository {
    override val source = MangaDexSource
    override val sortOrders = setOf(SortOrder.POPULARITY, SortOrder.RELEVANCE)
    override var defaultSortOrder = SortOrder.POPULARITY
    override val listPagingMode = ContentRepository.ListPagingMode.PAGE_INDEX
    override val filterCapabilities = ContentListFilterCapabilities(isSearchSupported = true)

    override suspend fun getFilterOptions() = ContentListFilterOptions()

    override fun getRequestHeaders(): Map<String, String> = mapOf("User-Agent" to API_USER_AGENT)

    override suspend fun getList(offset: Int, order: SortOrder?, filter: ContentListFilter?): List<Content> {
        val query = filter?.query.orEmpty().trim()
        val parameters = buildList {
            add("limit" to "20")
            add("offset" to (offset * 20).toString())
            add("includes[]" to "cover_art")
            if (query.isNotEmpty()) add("title" to query)
            if (query.isEmpty() || order == SortOrder.POPULARITY) add("order[followedCount]" to "desc")
            add("contentRating[]" to "safe")
            add("contentRating[]" to "suggestive")
            if (!settings.isNsfwContentDisabled) add("contentRating[]" to "erotica")
        }
        return request("manga", parameters).optJSONArray("data").objects().mapNotNull { it.toContent() }.toList()
    }

    internal suspend fun volumeCover(manga: Content, volume: Int): String? {
        val id = manga.url.substringAfterLast('/').asUuid() ?: return null
        if (volume <= 0) return null
        var offset = 0
        do {
            val json = request("cover", listOf("manga[]" to id.toString(), "limit" to "100", "offset" to offset.toString(),
                "order[volume]" to "asc"))
            val records = json.optJSONArray("data") ?: return null
            val attributes = records.objects().mapNotNull { it.optJSONObject("attributes") }
                .firstOrNull { it.optString("volume").toFloatOrNull() == volume.toFloat() }
            val file = attributes?.optString("fileName")?.takeIf { Regex("[a-zA-Z0-9._-]+").matches(it) }
            if (file != null) return "https://uploads.mangadex.org/covers/$id/$file.256.jpg"
            if (records.length() == 0) break
            offset += records.length()
        } while (offset < json.optInt("total") && offset < 1000)
        return null
    }

    override suspend fun getDetails(manga: Content): Content {
        val id = manga.url.substringAfterLast('/').asUuid() ?: return manga.copy(chapters = emptyList())
        val languages = setOf(Locale.getDefault().language, "en")
        val chapters = buildList {
            var offset = 0
            do {
                val parameters = languages.map { "translatedLanguage[]" to it } + listOf(
                    "limit" to "500", "offset" to offset.toString(), "includeExternalUrl" to "0",
                    "order[volume]" to "asc", "order[chapter]" to "asc",
                )
                val response = request("manga/$id/feed", parameters)
                val page = response.optJSONArray("data")
                addAll(page.objects().mapNotNull { it.toChapter() })
                offset += page?.length() ?: 0
            } while ((page?.length() ?: 0) > 0 && offset < minOf(response.optInt("total"), 10_000))
        }
        return manga.copy(chapters = chapters.distinctBy { Triple(it.branch, it.volume, it.number) })
    }

    override suspend fun getPages(chapter: ContentChapter, nextChapterUrl: String?): List<ContentPage> {
        val id = chapter.url.substringAfterLast('/').asUuid() ?: return emptyList()
        val response = request("at-home/server/$id")
        val entry = response.getJSONObject("chapter")
        val base = response.getString("baseUrl").toHttpUrl().takeIf { it.isHttps } ?: return emptyList()
        val hash = entry.getString("hash")
        val pages = entry.getJSONArray("data")
        return List(pages.length()) { index ->
            val url = base.newBuilder().addPathSegment("data").addPathSegment(hash)
                .addPathSegment(pages.getString(index)).build()
            ContentPage(
                id = chapter.id xor index.toLong(),
                url = url.toString(),
                preview = null,
                headers = getRequestHeaders(),
                source = source,
            )
        }
    }

    override suspend fun getPageUrl(page: ContentPage) = page.url

    override suspend fun getRelated(seed: Content): List<Content> = emptyList()

    private suspend fun request(path: String, parameters: List<Pair<String, String>> = emptyList()): JSONObject {
        val url = API.newBuilder().addPathSegments(path)
        parameters.forEach { (key, value) -> url.addQueryParameter(key, value) }
        val request = Request.Builder().url(url.build()).header("User-Agent", API_USER_AGENT).build()
        return client.newCall(request).await().use { response ->
            if (!response.isSuccessful) throw IOException("MangaDex HTTP ${response.code}")
            JSONObject(response.body.string())
        }
    }

    private fun JSONObject.toContent(): Content? {
        val id = optString("id").asUuid() ?: return null
        val attributes = optJSONObject("attributes") ?: return null
        val titleMap = attributes.optJSONObject("title") ?: return null
        val title = titleMap.label() ?: return null
        val alternatives = (sequenceOf(titleMap) + attributes.optJSONArray("altTitles").objects())
            .flatMap { entry -> entry.keys().asSequence().map { entry.optString(it) } }
            .filter { it.isNotBlank() && it != title }.toSet()
        val coverFile = optJSONArray("relationships").objects().firstOrNull { it.optString("type") == "cover_art" }
            ?.optJSONObject("attributes")?.optString("fileName")?.takeIf(String::isNotBlank)
        val url = "https://mangadex.org/title/$id"
        return Content(
            id = id.contentId(),
            title = title,
            altTitles = alternatives,
            url = url,
            publicUrl = url,
            rating = -1f,
            contentRating = when (attributes.optString("contentRating")) {
                "safe" -> ContentRating.SAFE
                "suggestive" -> ContentRating.SUGGESTIVE
                "erotica" -> ContentRating.ADULT
                else -> null
            },
            coverUrl = coverFile?.let { "https://uploads.mangadex.org/covers/$id/$it.256.jpg" },
            tags = emptySet(),
            state = null,
            authors = emptySet(),
            description = attributes.optJSONObject("description")?.label(),
            chapters = null,
            source = source,
            sourceData = attributes.optJSONObject("links")?.optString("mal")?.takeIf(String::isNotBlank),
        )
    }

    private fun JSONObject.toChapter(): ContentChapter? {
        val id = optString("id").asUuid() ?: return null
        val attributes = optJSONObject("attributes") ?: return null
        if (attributes.optInt("pages") == 0 || !attributes.isNull("externalUrl")) return null
        val language = attributes.optString("translatedLanguage")
        return ContentChapter(
            id = id.contentId(),
            title = attributes.optString("title").takeUnless { attributes.isNull("title") || it.isBlank() },
            number = attributes.optString("chapter").toFloatOrNull() ?: 0f,
            volume = attributes.optString("volume").toIntOrNull() ?: 0,
            url = "https://mangadex.org/chapter/$id",
            scanlator = null,
            uploadDate = 0L,
            branch = language,
            source = source,
        )
    }

    private fun JSONObject.label(): String? =
        (sequenceOf(optString(Locale.getDefault().language), optString("en"), optString("ja-ro")) +
            keys().asSequence().map { optString(it) }).firstOrNull(String::isNotBlank)

    private fun JSONArray?.objects() = if (this == null) emptySequence() else (0 until length()).asSequence()
        .mapNotNull(::optJSONObject)

    private fun String.asUuid() = runCatching { UUID.fromString(this) }.getOrNull()

    private fun UUID.contentId() = (mostSignificantBits xor leastSignificantBits) and Long.MAX_VALUE

    private companion object {
        val API = "https://api.mangadex.org/".toHttpUrl()
        const val API_USER_AGENT = "Amuratsu/${BuildConfig.VERSION_NAME} (https://github.com/amurapan/amuratsu)"
    }
}
