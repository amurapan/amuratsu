package org.skepsun.kototoro.favourites.domain

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.skepsun.kototoro.core.network.BaseHttpClient
import org.skepsun.kototoro.core.parser.ContentDataRepository
import org.skepsun.kototoro.home.data.catalogLibraryOrigin
import org.skepsun.kototoro.parsers.model.Content
import org.skepsun.kototoro.parsers.util.await
import org.skepsun.kototoro.parsers.util.runCatchingCancellable

internal data class LibraryRelease(val work: Long, val whenMs: Long, val label: String, val original: Boolean)
internal data class CalendarBatch(val events: List<LibraryRelease> = emptyList(), val failedProvider: String? = null)

class LibraryReleaseCalendar @Inject constructor(@BaseHttpClient client: dagger.Lazy<OkHttpClient>, private val db: ContentDataRepository) {
    private val http by lazy { client.get().newBuilder().callTimeout(12, TimeUnit.SECONDS).build() }
    private suspend fun fetch(url: String): String =
        http.newCall(Request.Builder().url(url).header("User-Agent", "Amuratsu (github.com/amurapan/amuratsu)").build()).await().use {
            if (!it.isSuccessful) throw java.io.IOException("HTTP ${it.code}")
            it.body.string()
        }

    internal fun week(works: List<Content>, day: LocalDate, zone: ZoneId) = channelFlow {
        val window = day.atStartOfDay(zone).toInstant().toEpochMilli() until day.plusDays(7).atStartOfDay(zone).toInstant().toEpochMilli()
        suspend fun provider(name: String, load: suspend () -> List<LibraryRelease>) {
            val result = runCatchingCancellable { load().filter { it.whenMs in window } }
            send(result.fold({ CalendarBatch(it) }, { CalendarBatch(failedProvider = name) }))
        }
        launch {
            for (batch in works.chunked(30)) provider("Amuratsu") {
                batch.flatMap { work ->
                    db.findContentById(work.id, withChapters = true)?.chapters.orEmpty().filter { it.uploadDate in window }.map {
                        LibraryRelease(work.id, it.uploadDate, listOfNotNull(it.numberString(), it.title, it.scanlator).joinToString(" · "), false)
                    }
                }
            }
        }
        val anime = works.mapNotNull { work -> catalogLibraryOrigin(work.id)?.takeIf { it.url?.contains("/animes/") == true }?.let { it.remoteId to work.id } }.toMap()
        if (anime.isNotEmpty()) launch { provider("Shikimori") {
            val data = JSONArray(fetch("https://shikimori.io/api/calendar"))
            buildList {
                for (index in 0 until data.length()) {
                    val item = data.getJSONObject(index)
                    val id = anime[item.optJSONObject("anime")?.optLong("id")] ?: continue
                    val time = item.optString("next_episode_at").instantOrNull() ?: continue
                    add(LibraryRelease(id, time, "#${item.optInt("next_episode")}", true))
                }
            }
        } }
        val pool = Semaphore(3)
        for (work in works) {
            val id = Regex("^https://(?:www\\.)?tvmaze\\.com/shows/([0-9]+)(?:/.*)?$").matchEntire(work.publicUrl)?.groupValues?.get(1) ?: continue
            launch { pool.withPermit { provider("TVmaze") {
                val show = JSONObject(fetch("https://api.tvmaze.com/shows/$id?embed=nextepisode"))
                val next = show.optJSONObject("_embedded")?.optJSONObject("nextepisode")
                val time = next?.optString("airstamp")?.instantOrNull()
                if (time == null) emptyList() else listOf(LibraryRelease(work.id, time, "S${next.optInt("season")} · E${next.optInt("number")}", true))
            } } }
        }
    }.flowOn(Dispatchers.IO)

    private fun String.instantOrNull() = kotlin.runCatching { Instant.parse(this).toEpochMilli() }.getOrNull()
}
