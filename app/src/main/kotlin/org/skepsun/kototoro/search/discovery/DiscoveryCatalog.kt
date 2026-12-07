package org.skepsun.kototoro.search.discovery

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.skepsun.kototoro.core.network.BaseHttpClient
import org.skepsun.kototoro.parsers.util.await
import java.io.IOException

@Singleton
class DiscoveryCatalog @Inject constructor(@BaseHttpClient client: dagger.Lazy<OkHttpClient>) {
    private val http by lazy { client.get().newBuilder().callTimeout(12, java.util.concurrent.TimeUnit.SECONDS).build() }

    internal suspend fun list(format: DiscoveryFormat, query: String = ""): List<DiscoveryTitle> = withContext(Dispatchers.IO) {
        val search = query.isNotBlank()
        val cyrillic = query.any { it in 'А'..'я' || it == 'ё' || it == 'Ё' }
        val endpoint = when (format) {
            DiscoveryFormat.ANIME -> "https://shikimori.io/api/animes"
            DiscoveryFormat.MANGA -> "https://shikimori.io/api/mangas"
            DiscoveryFormat.NOVELS -> "https://shikimori.io/api/ranobe"
            DiscoveryFormat.BOOKS -> "https://gutendex.com/books/"
            DiscoveryFormat.MOVIES -> if (search) "https://${if (cyrillic) "ru" else "en"}.wikipedia.org/w/api.php" else "https://itunes.apple.com/us/rss/topmovies/limit=25/json"
            DiscoveryFormat.SERIES -> if (search) "https://api.tvmaze.com/search/shows" else "https://api.tvmaze.com/shows"
        }
        val url = endpoint.toHttpUrl().newBuilder().apply {
            when (format) {
                DiscoveryFormat.ANIME, DiscoveryFormat.MANGA, DiscoveryFormat.NOVELS -> {
                    addQueryParameter("limit", "24")
                    addQueryParameter("censored", "true")
                    if (search) addQueryParameter("search", query) else addQueryParameter("order", "popularity")
                }
                DiscoveryFormat.BOOKS -> if (search) addQueryParameter("search", query)
                DiscoveryFormat.MOVIES -> if (search) {
                    val title = query.replace('"', ' ').take(160)
                    val template = if (cyrillic) "Фильм" else "Infobox film"
                    addQueryParameter("action", "query")
                    addQueryParameter("generator", "search")
                    addQueryParameter("gsrsearch", "intitle:\"$title\" hastemplate:\"$template\"")
                    addQueryParameter("gsrlimit", "12")
                    addQueryParameter("format", "json")
                    addQueryParameter("formatversion", "2")
                    addQueryParameter("prop", "info|pageimages")
                    addQueryParameter("inprop", "url")
                    addQueryParameter("piprop", "thumbnail")
                    addQueryParameter("pithumbsize", "160")
                }
                DiscoveryFormat.SERIES -> if (search) addQueryParameter("q", query) else addQueryParameter("page", "0")
            }
        }.build()
        val request = Request.Builder().url(url).header("User-Agent", "Amuratsu (github.com/amurapan/amuratsu)").build()
        val raw = http.newCall(request).await().use {
            if (!it.isSuccessful) throw IOException("HTTP ${it.code}")
            it.body.string()
        }
        val entries = when (format) {
            DiscoveryFormat.BOOKS -> JSONObject(raw).getJSONArray("results")
            DiscoveryFormat.MOVIES -> if (search) JSONObject(raw).optJSONObject("query")?.optJSONArray("pages") ?: JSONArray()
                else JSONObject(raw).getJSONObject("feed").getJSONArray("entry")
            else -> JSONArray(raw)
        }
        buildList {
            for (i in 0 until minOf(32, entries.length())) {
                val item = entries.optJSONObject(i) ?: continue
                val title = when (format) {
                    DiscoveryFormat.ANIME, DiscoveryFormat.MANGA, DiscoveryFormat.NOVELS -> DiscoveryTitle(
                        format, item.optString("name"), item.optString("russian"),
                        trackingId = item.optLong("id").takeIf { it > 0 && format != DiscoveryFormat.NOVELS },
                        credit = item.text("aired_on").take(4),
                        cover = item.optJSONObject("image")?.text("preview")?.takeIf { it.startsWith("/") }?.let { "https://shikimori.io$it" },
                        url = item.text("url").takeIf { it.startsWith("/") }?.let { "https://shikimori.io$it" },
                    )
                    DiscoveryFormat.BOOKS -> DiscoveryTitle(format, item.text("title"),
                        credit = item.optJSONArray("authors")?.optJSONObject(0)?.text("name").orEmpty(),
                        cover = item.optJSONObject("formats")?.text("image/jpeg"),
                        url = "https://www.gutenberg.org/ebooks/${item.getInt("id")}",
                    )
                    DiscoveryFormat.MOVIES -> if (search) DiscoveryTitle(format, item.text("title").substringBefore(" ("),
                        credit = "Wikipedia", cover = item.optJSONObject("thumbnail")?.text("source"), url = item.text("fullurl"))
                    else DiscoveryTitle(format, item.label("im:name"), credit = item.label("im:releaseDate").take(4),
                        cover = item.optJSONArray("im:image")?.optJSONObject(2)?.text("label"), url = item.label("id"))
                    DiscoveryFormat.SERIES -> (item.optJSONObject("show") ?: item).let { show ->
                        DiscoveryTitle(format, show.text("name"), credit = show.text("premiered").take(4),
                            cover = show.optJSONObject("image")?.text("medium"), url = show.text("url"))
                    }
                }
                if (title.name.isNotBlank()) add(title)
            }
        }.distinctBy { it.url ?: it.name }
    }

    private fun JSONObject.text(key: String) = if (isNull(key)) "" else optString(key)
    private fun JSONObject.label(key: String) = optJSONObject(key)?.text("label").orEmpty()
}
