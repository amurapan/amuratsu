package org.skepsun.kototoro.search.discovery

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import org.skepsun.kototoro.video.player.VideoPlayerEngine

@Singleton
class ObservedTracks @Inject constructor(@ApplicationContext context: Context) {
    private val preferences = context.getSharedPreferences("amuratsu_track_catalog", Context.MODE_PRIVATE)
    private val isoLanguages by lazy {
        Locale.getISOLanguages().associateBy { runCatching { Locale.forLanguageTag(it).isO3Language }.getOrDefault(it) }
    }

    internal fun rememberSource(catalogId: Long, sourceId: Long) = synchronized(preferences) {
        val key = "sources/$catalogId"
        val old = preferences.getStringSet(key, emptySet()).orEmpty()
        if (sourceId.toString() !in old) preferences.edit().putStringSet(key, old + sourceId.toString()).apply()
    }

    internal fun record(work: Long, episode: Long, audio: List<VideoPlayerEngine.TrackInfo>, subs: List<VideoPlayerEngine.TrackInfo>) {
        val editor = preferences.edit()
        var changed = false
        fun recordTracks(group: String, tracks: List<VideoPlayerEngine.TrackInfo>) {
            val languages = tracks.mapNotNull { track ->
                val code = track.language?.trim()?.substringBefore('-')?.lowercase(Locale.ROOT)
                if (code == null || code == "und") null else (isoLanguages[code] ?: code).takeIf { it.length == 2 }
            }.toSet()
            if (languages.isNotEmpty()) {
                val key = "$group/$work"
                val previous = preferences.getStringSet(key, emptySet()).orEmpty()
                if (!previous.containsAll(languages)) {
                    editor.putStringSet(key, previous + languages)
                    changed = true
                }
            }
            val labels = tracks.mapNotNull { it.title?.ifBlank { null } ?: it.language?.ifBlank { null } }.toSet()
            val key = "$group/$work/$episode"
            if (labels.isNotEmpty() && preferences.getStringSet(key, null) != labels) {
                editor.putStringSet(key, labels)
                changed = true
            }
        }
        synchronized(preferences) {
            recordTracks("audio", audio)
            recordTracks("subs", subs)
            if (changed) editor.apply()
        }
    }

    internal fun withLanguages(title: DiscoveryTitle): DiscoveryTitle {
        if (title.format !in setOf(DiscoveryFormat.ANIME, DiscoveryFormat.MOVIES, DiscoveryFormat.SERIES)) return title
        val sources = preferences.getStringSet("sources/${title.libraryContent().id}", null) ?: return title
        fun known(type: String) = sources.flatMap { preferences.getStringSet("$type/$it", emptySet()).orEmpty() }.distinct()
        return title.copy(audioLanguages = (title.audioLanguages + known("audio")).distinct(),
            subtitleLanguages = (title.subtitleLanguages + known("subs")).distinct())
    }

    internal fun labels(work: Long, episode: Long, type: String): Set<String> =
        preferences.getStringSet("$type/$work/$episode", emptySet()).orEmpty()
}
