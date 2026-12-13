package org.skepsun.kototoro.search.discovery

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.skepsun.kototoro.parsers.util.runCatchingCancellable
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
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


    internal suspend fun streamingServices(id: Long): List<Pair<String, String>> = withContext(Dispatchers.IO) {
        require(id > 0)
        val query = "query(\$id:Int!){Media(idMal:\$id,type:ANIME){externalLinks{site type url}}}"
        val body = JSONObject().put("query", query).put("variables", JSONObject().put("id", id)).toString()
        val request = Request.Builder().url("https://graphql.anilist.co")
            .post(body.toRequestBody("application/json".toMediaType())).build()
        http.newCall(request).await().use { response ->
            if (!response.isSuccessful) throw IOException("AniList HTTP ${response.code}")
            val data = JSONObject(response.body.string())
            if (data.has("errors")) throw IOException("AniList query unavailable")
            val links = data.getJSONObject("data").optJSONObject("Media")?.optJSONArray("externalLinks") ?: JSONArray()
            (0 until links.length()).mapNotNull { i ->
                val entry = links.getJSONObject(i)
                if (entry.optString("type") != "STREAMING") return@mapNotNull null
                val url = entry.optString("url").toHttpUrlOrNull() ?: return@mapNotNull null
                val name = entry.optString("site").trim().takeIf(String::isNotEmpty) ?: return@mapNotNull null
                name to url.newBuilder().scheme("https").build().toString()
            }.distinct()
        }
    }

    internal suspend fun sharedTitle(link: String): DiscoveryTitle? = withContext(Dispatchers.IO) {
        val uri = link.toHttpUrlOrNull() ?: return@withContext null
        val parts = uri.pathSegments
        val host = uri.host.removePrefix("www.")
        val id = parts.getOrNull(1)?.takeIf { it.length in 1..12 && it.all(Char::isDigit) }
        val format: DiscoveryFormat
        val endpoint = when {
            host == "gutenberg.org" && parts.firstOrNull() == "ebooks" && id != null -> {
                format = DiscoveryFormat.BOOKS
                "https://www.gutenberg.org/ebooks/$id"
            }
            host == "tvmaze.com" && parts.firstOrNull() == "shows" && id != null -> {
                format = DiscoveryFormat.SERIES
                "https://api.tvmaze.com/shows/$id"
            }
            host in setOf("en.wikipedia.org", "ru.wikipedia.org") && parts.size == 2 && parts[0] == "wiki" -> {
                format = DiscoveryFormat.MOVIES
                "https://$host/w/api.php".toHttpUrl().newBuilder().addQueryParameter("action", "query")
                    .addQueryParameter("prop", "info|description|pageimages").addQueryParameter("inprop", "url")
                    .addQueryParameter("format", "json").addQueryParameter("redirects", "1")
                    .addQueryParameter("titles", parts[1]).build().toString()
            }
            else -> return@withContext null
        }
        val request = Request.Builder().url(endpoint).header("User-Agent", "Amuratsu (github.com/amurapan/amuratsu)").build()
        val raw = http.newCall(request).await().use { if (!it.isSuccessful) return@withContext null; it.body.string() }
        if (format == DiscoveryFormat.BOOKS) {
            val doc = org.jsoup.Jsoup.parse(raw, endpoint)
            val title = doc.select("table.bibrec tr").firstOrNull { it.selectFirst("th")?.text() == "Title" }
                ?.selectFirst("td")?.text()?.takeIf(String::isNotBlank) ?: doc.selectFirst("#book_title")?.text()
                ?: return@withContext null
            val credit = doc.select("a[itemprop=creator]").joinToString(", ") { it.text() }
            return@withContext DiscoveryTitle(format, title, credit = credit, url = endpoint,
                cover = "https://www.gutenberg.org/cache/epub/$id/pg$id.cover.medium.jpg")
        }
        val data = JSONObject(raw)
        val work = when (format) {
            DiscoveryFormat.SERIES -> DiscoveryTitle(format, data.text("name"), credit = data.text("premiered").take(4),
                cover = data.optJSONObject("image")?.text("medium"), url = data.text("url"))
            else -> {
                val pages = data.optJSONObject("query")?.optJSONObject("pages") ?: return@withContext null
                val film = pages.keys().asSequence().firstOrNull()?.let(pages::optJSONObject) ?: return@withContext null
                val description = film.text("description")
                if (listOf(" film", "movie", "фильм").none { description.contains(it, ignoreCase = true) }) return@withContext null
                DiscoveryTitle(format, film.text("title"), credit = description, cover = film.optJSONObject("thumbnail")?.text("source"), url = film.text("fullurl"))
            }
        }
        work.takeIf { it.name.isNotBlank() && !it.url.isNullOrBlank() }
    }

    internal suspend fun related(work: DiscoveryTitle): List<RelatedEdition> = withContext(Dispatchers.IO) {
        val id = work.trackingId ?: return@withContext emptyList()
        val kind = when (work.format) { DiscoveryFormat.ANIME -> "animes"; DiscoveryFormat.NOVELS -> "ranobe"; else -> "mangas" }
        val request = Request.Builder().url("https://shikimori.io/api/$kind/$id/related")
            .header("User-Agent", "Amuratsu (github.com/amurapan/amuratsu)").build()
        val array = http.newCall(request).await().use { if (!it.isSuccessful) throw IOException("HTTP ${it.code}"); JSONArray(it.body.string()) }
        buildList {
            for (i in 0 until array.length()) {
                val rel = array.getJSONObject(i)
                val entry = rel.optJSONObject("anime") ?: rel.optJSONObject("manga") ?: continue
                val format = when {
                    rel.optJSONObject("anime") != null -> DiscoveryFormat.ANIME
                    entry.text("kind") in setOf("novel", "light_novel") -> DiscoveryFormat.NOVELS
                    else -> DiscoveryFormat.MANGA
                }
                val path = entry.text("url").takeIf { it.startsWith("/") } ?: continue
                val date = entry.text("aired_on")
                val title = DiscoveryTitle(format, entry.text("name"), entry.text("russian"), date.take(4),
                    cover = entry.optJSONObject("image")?.text("preview")?.takeIf { it.startsWith("/") }?.let { "https://shikimori.io$it" },
                    url = "https://shikimori.io$path", trackingId = entry.optLong("id").takeIf { it > 0 })
                add(RelatedEdition(title, rel.text("relation"), date))
            }
        }.distinctBy { it.title.url }
    }

    internal suspend fun family(root: DiscoveryTitle, expand: Boolean): FamilyEditions {
        val initial = related(root)
        val editions = initial.associateByTo(linkedMapOf()) { it.title.url ?: it.title.name }
        val rootKey = root.url ?: root.name
        val before = mutableSetOf<Pair<String, String>>()
        fun connect(key: String, list: List<RelatedEdition>) {
            for (row in list) {
                val other = row.title.url ?: row.title.name
                when (row.relationship.lowercase()) {
                    "prequel" -> before.add(other to key)
                    "sequel" -> before.add(key to other)
                }
            }
        }
        connect(rootKey, initial)
        if (expand) {
            val visited = mutableSetOf(rootKey)
            var frontier = initial
            while (visited.size < 13) {
                val next = frontier.filter { it.title.format == root.format && it.order in setOf(0, 2) &&
                    (it.title.url ?: it.title.name) !in visited }.distinctBy { it.title.url }.take(minOf(4, 13 - visited.size))
                if (next.isEmpty()) break
                val discovered = coroutineScope {
                    next.map { row -> async {
                        row to runCatchingCancellable { related(row.title) }.getOrDefault(emptyList())
                    } }.awaitAll()
                }
                for ((node, links) in discovered) {
                    val key = node.title.url ?: node.title.name
                    visited.add(key)
                    connect(key, links)
                    links.forEach { link -> editions.putIfAbsent(link.title.url ?: link.title.name, link) }
                }
                frontier = editions.values.toList()
            }
        }
        editions.remove(rootKey)
        return FamilyEditions(root, editions.values.toList(), before)
    }

    internal suspend fun credits(editions: List<RelatedEdition>): Map<Pair<Boolean, Long>, String> = withContext(Dispatchers.IO) {
        val fields = listOf("animes" to true, "mangas" to false).mapNotNull { (field, anime) ->
            val ids = editions.asSequence().filter { (it.title.format == DiscoveryFormat.ANIME) == anime }
                .mapNotNull { it.title.trackingId }.filter { it > 0 }.distinct().take(50).toList()
            if (ids.isEmpty()) null else "$field(ids: \"${ids.joinToString(",")}\", limit: ${ids.size}) { id personRoles { rolesEn rolesRu person { name } } }"
        }
        if (fields.isEmpty()) return@withContext emptyMap()
        val body = JSONObject().put("query", fields.joinToString(" ", "{ ", " }")).toString()
        val request = Request.Builder().url("https://shikimori.io/api/graphql")
            .post(body.toRequestBody("application/json".toMediaType())).header("User-Agent", "Amuratsu (github.com/amurapan/amuratsu)").build()
        val result = http.newCall(request).await().use { if (!it.isSuccessful) return@withContext emptyMap()
            JSONObject(it.body.string()).optJSONObject("data") } ?: return@withContext emptyMap()
        buildMap {
            for ((field, anime) in listOf("animes" to true, "mangas" to false)) {
                val list = result.optJSONArray(field) ?: continue
                val priority = if (anime) listOf("Director", "Original Creator") else listOf("Story & Art", "Story", "Original Creator", "Art")
                for (i in 0 until list.length()) {
                    val work = list.optJSONObject(i) ?: continue
                    val staff = work.optJSONArray("personRoles") ?: continue
                    val credits = buildList<Pair<Int, String>> {
                        for (j in 0 until staff.length()) {
                            val item = staff.optJSONObject(j) ?: continue
                            val name = item.optJSONObject("person")?.text("name").orEmpty()
                            val roles = item.optJSONArray("rolesEn") ?: continue
                            val rank = (0 until roles.length()).map { priority.indexOf(roles.optString(it)) }
                                .filter { it >= 0 }.minOrNull() ?: continue
                            if (name.isNotBlank()) add(rank to name)
                        }
                    }
                    val rank = credits.minOfOrNull { it.first } ?: continue
                    put(anime to work.optLong("id"), credits.filter { it.first == rank }.map { it.second }.distinct().take(3).joinToString(", "))
                }
            }
        }
    }

    internal suspend fun fanfiction(filter: FanfictionFilter) = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(filter.url()).header("User-Agent", "Amuratsu (github.com/amurapan/amuratsu)").build()
        http.newCall(request).await().use {
            if (!it.isSuccessful) throw IOException("HTTP ${it.code}")
            parseFanfictionPage(it.body.string())
        }
    }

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
                    addQueryParameter("prop", "info|pageimages|description")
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
                        trackingId = item.optLong("id").takeIf { it > 0 },
                        credit = item.text("aired_on").take(4),
                        cover = item.optJSONObject("image")?.text("preview")?.takeIf { it.startsWith("/") }?.let { "https://shikimori.io$it" },
                        url = item.text("url").takeIf { it.startsWith("/") }?.let { "https://shikimori.io$it" },
                    )
                    DiscoveryFormat.BOOKS -> DiscoveryTitle(format, item.text("title"),
                        credit = item.optJSONArray("authors")?.optJSONObject(0)?.text("name").orEmpty(),
                        cover = item.optJSONObject("formats")?.text("image/jpeg"),
                        isAudiobook = item.text("media_type").equals("Sound", ignoreCase = true),
                        textLanguages = item.optJSONArray("languages")?.let { langs -> List(langs.length()) { langs.optString(it) } }.orEmpty(),
                        url = "https://www.gutenberg.org/ebooks/${item.getInt("id")}",
                    )
                    DiscoveryFormat.MOVIES -> if (search) DiscoveryTitle(format, item.text("title"),
                        credit = item.text("description").ifBlank { "Wikipedia" }, cover = item.optJSONObject("thumbnail")?.text("source"), url = item.text("fullurl"))
                    else DiscoveryTitle(format, item.label("im:name"), credit = item.label("im:releaseDate").take(4),
                        cover = item.optJSONArray("im:image")?.optJSONObject(2)?.text("label"), url = item.label("id"))
                    DiscoveryFormat.SERIES -> (item.optJSONObject("show") ?: item).let { show ->
                        DiscoveryTitle(format, show.text("name"), credit = show.text("premiered").take(4),
                            cover = show.optJSONObject("image")?.text("medium"), url = show.text("url"),
                            minutes = show.optInt("averageRuntime", show.optInt("runtime")).takeIf { it > 0 })
                    }
                }
                if (title.name.isNotBlank()) add(title)
            }
        }.distinctBy { it.url ?: it.name }
    }

    private fun JSONObject.text(key: String) = if (isNull(key)) "" else optString(key)
    private fun JSONObject.label(key: String) = optJSONObject(key)?.text("label").orEmpty()
}
