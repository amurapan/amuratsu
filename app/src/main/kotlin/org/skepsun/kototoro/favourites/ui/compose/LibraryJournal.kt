package org.skepsun.kototoro.favourites.ui.compose

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import org.json.JSONArray
import org.json.JSONObject
import org.skepsun.kototoro.core.model.cinemaKind
import org.skepsun.kototoro.parsers.model.Content
import org.skepsun.kototoro.search.discovery.*

internal class LibraryJournal(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("amuratsu_library_journal", Context.MODE_PRIVATE)
    fun changes() = callbackFlow {
        val observer = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> trySend(Unit) }
        prefs.registerOnSharedPreferenceChangeListener(observer)
        trySend(Unit)
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(observer) }
    }.conflate()

    fun reason(id: Long) = prefs.getString("reason:$id", "").orEmpty()
    fun saveReason(id: Long, reason: String) = prefs.edit { putString("reason:$id", reason.trim().take(320)) }
    fun queue(): List<Long> = prefs.getString("queue", "").orEmpty().split(',').mapNotNull(String::toLongOrNull)

    fun changeQueue(change: (List<Long>) -> List<Long>) = synchronized(prefs) {
        val next = change(queue()).distinct()
        prefs.edit { putString("queue", next.joinToString(",")) }
    }
    fun snoozeUntil(id: Long, date: java.time.LocalDate) = prefs.edit {
        putLong("until:$id", date.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli())
    }
    fun hidden(id: Long) = prefs.getLong("until:$id", 0L) > System.currentTimeMillis()
}

internal fun Content.asPortableTitle(): DiscoveryTitle {
    discoveryTitle()?.let { return it }
    val format = when {
        cinemaKind()?.name == "MOVIE" -> DiscoveryFormat.MOVIES
        cinemaKind() != null -> DiscoveryFormat.SERIES
        source.contentType?.name?.contains("VIDEO") == true -> DiscoveryFormat.ANIME
        source.contentType?.name?.contains("NOVEL") == true -> DiscoveryFormat.BOOKS
        else -> DiscoveryFormat.MANGA
    }
    return DiscoveryTitle(format, title, alternate = altTitles.firstOrNull().orEmpty(), credit = authors.joinToString(", "),
        cover = coverUrl, url = publicUrl.takeIf { it.startsWith("https://") })
}

internal fun writeShelf(titles: List<DiscoveryTitle>, name: String): String {
    val entries = JSONArray()
    for (title in titles) entries.put(JSONObject().apply {
        put("format", title.format.name)
        put("name", title.name)
        put("alternate", title.alternate)
        put("credit", title.credit)
        put("url", title.url)
        put("cover", title.cover)
        put("trackingId", title.trackingId)
    })
    return JSONObject().put("amuratsuShelf", 1).put("name", name).put("titles", entries).toString()
}

internal fun readShelf(text: String): List<DiscoveryTitle> {
    val root = JSONObject(text)
    require(root.getInt("amuratsuShelf") == 1)
    val entries = root.getJSONArray("titles")
    require(entries.length() in 1..5000)
    return buildList {
        for (index in 0 until entries.length()) {
            val row = entries.getJSONObject(index)
            val format = DiscoveryFormat.entries.find { it.name == row.optString("format") } ?: continue
            val name = row.optString("name").trim().take(512).ifEmpty { continue }
            fun url(field: String) = row.optString(field).takeIf { it.length <= 4096 && it.startsWith("https://") }
            val link = url("url")
            // Native IDs are derived from the matching catalog URL, never taken from an imported database.
            val native = link?.let { kotlin.runCatching { java.net.URI(it) }.getOrNull() }
                ?.takeIf { it.host in setOf("shikimori.one", "shikimori.io") }
                ?.path?.let { Regex("^/(?:animes|mangas|ranobe)/[a-z]?([0-9]+)(?:-|/|$)").find(it) }
                ?.groupValues?.get(1)?.toLongOrNull()
            add(DiscoveryTitle(format, name, row.optString("alternate").take(512), row.optString("credit").take(512),
                url("cover"), link, trackingId = native))
        }
    }.distinctBy { it.format to (it.url ?: it.name) }.also { require(it.isNotEmpty()) }
}
