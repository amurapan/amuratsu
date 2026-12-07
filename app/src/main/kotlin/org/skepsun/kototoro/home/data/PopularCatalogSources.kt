package org.skepsun.kototoro.home.data

import android.content.Context
import androidx.room.withTransaction
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.skepsun.kototoro.core.model.cinemaKind
import org.skepsun.kototoro.core.db.MangaDatabase
import org.skepsun.kototoro.core.model.getContentType
import org.skepsun.kototoro.core.model.isNsfw
import org.skepsun.kototoro.core.parser.ContentRepository
import org.skepsun.kototoro.core.parser.aniliberty.AniLibertyRepository
import org.skepsun.kototoro.core.parser.aniliberty.AniLibertySource
import org.skepsun.kototoro.core.parser.animevost.AnimeVostSource
import org.skepsun.kototoro.core.parser.builtinCatalogSources
import org.skepsun.kototoro.core.parser.mangadex.MangaDexSource
import org.skepsun.kototoro.core.parser.sameband.SameBandSource
import org.skepsun.kototoro.core.parser.starter.StarterSource
import org.skepsun.kototoro.explore.data.ContentSourcesRepository
import org.skepsun.kototoro.explore.data.SourceAvailabilityRepository
import org.skepsun.kototoro.parsers.model.Content
import org.skepsun.kototoro.parsers.model.ContentListFilter
import org.skepsun.kototoro.parsers.model.ContentType
import org.skepsun.kototoro.parsers.util.runCatchingCancellable
import org.skepsun.kototoro.settings.sources.test.SourceHealthStatus
import org.skepsun.kototoro.tracking.discovery.domain.TrackingSiteItemDetails
import org.skepsun.kototoro.tracking.discovery.domain.normalizeStrictTitleKey

@Singleton
class PopularCatalogSources @Inject constructor(
    @ApplicationContext context: Context,
    private val sources: ContentSourcesRepository,
    private val availability: SourceAvailabilityRepository,
    private val factory: ContentRepository.Factory,
    private val aniLiberty: AniLibertyRepository,
    private val database: MangaDatabase,
    private val observedTracks: org.skepsun.kototoro.search.discovery.ObservedTracks,
) {
    private val preferences = context.getSharedPreferences("popular_catalog_sources", Context.MODE_PRIVATE)

    internal data class Resolution(val matches: List<Content> = emptyList(), val hasSources: Boolean = false)

    internal suspend fun resolve(details: TrackingSiteItemDetails): Resolution = withContext(Dispatchers.IO) {
        val type = details.contentType ?: return@withContext Resolution()
        val anime = type == ContentType.VIDEO
        val knownTitles = listOfNotNull(details.title, details.altTitle).map(String::trim)
            .filter(String::isNotEmpty).distinct()
        if (knownTitles.isEmpty()) return@withContext Resolution()
        val health = availability.observeHealth().first()
        val preferred = preferredSource(details)
        val formatPreferred = preferences.getString("format:${type.name}", null)
        val locale = Locale.getDefault().language
        val eligible = sources.getEnabledSources().asSequence()
            .filter { source -> !source.isNsfw() && source !is StarterSource }
            .filter { source ->
                val sourceType = source.getContentType()
                if (anime) sourceType == ContentType.VIDEO else if (type == ContentType.NOVEL) sourceType == ContentType.NOVEL else sourceType in setOf(
                    ContentType.MANGA, ContentType.MANHUA, ContentType.MANHWA, ContentType.ONE_SHOT,
                )
            }
            .distinctBy { it.name }
            .sortedWith(compareByDescending<org.skepsun.kototoro.parsers.model.ContentSource> { it.name == preferred }
                .thenByDescending { it.name == formatPreferred }
                .thenByDescending { it in builtinCatalogSources }
                .thenByDescending { health[it.name]?.status == SourceHealthStatus.VERIFIED }
                .thenByDescending { it.locale.substringBefore('-') == locale }
                .thenByDescending { health[it.name]?.latest?.checkedAt ?: 0 })
            .take(8)
            .toList()

        val matches = ArrayList<Content>(5)
        for (batch in eligible.chunked(4)) {
            matches += coroutineScope {
                batch.map { source ->
                    async {
                        withTimeoutOrNull(8_000) {
                            runCatchingCancellable {
                                if (source == AniLibertySource) {
                                    aniLiberty.findRelease(details.remoteId, knownTitles)
                                } else {
                                    findMatch(factory.create(source), knownTitles, details.year, details.remoteId)
                                }
                            }.getOrNull()
                        }
                    }
                }.awaitAll().filterNotNull()
            }
            if (matches.size >= 5) break
        }
        val chosen = matches.take(5)
        val id = org.skepsun.kototoro.details.ui.model.DetailsOrigin.TrackingItem(
            details.service.id.toString(), details.remoteId, details.url, true,
        ).catalogLibraryId()
        if (id != null && anime) chosen.forEach { observedTracks.rememberSource(id, it.id) }
        Resolution(chosen, eligible.isNotEmpty())
    }

    fun preferredSource(details: TrackingSiteItemDetails): String? =
        preferences.getString(preferenceKey(details), null)

    fun rememberSource(details: TrackingSiteItemDetails, source: Content) {
        preferences.edit().putString(preferenceKey(details), source.source.name).apply()
    }

    fun setFormatPreference(type: ContentType, name: String) {
        preferences.edit().putString("format:${type.name}", name).apply()
    }

    private fun matchingChapters(previous: Content, chapterId: Long, target: Content): List<org.skepsun.kototoro.parsers.model.ContentChapter> {
        val original = previous.chapters.orEmpty().firstOrNull { it.id == chapterId } ?: return emptyList()
        val title = original.title?.let(::normalizeStrictTitleKey)?.takeIf(String::isNotEmpty)
        val chapters = target.chapters.orEmpty()
        val numbered = chapters.filter { original.number > 0 && it.number == original.number && it.volume == original.volume }
        val candidates = numbered.ifEmpty { chapters.filter { title != null && it.title?.let(::normalizeStrictTitleKey) == title } }
        return candidates.filter { title != null && it.title?.let(::normalizeStrictTitleKey) == title }.ifEmpty { candidates }
    }

    suspend fun ambiguousMatches(previous: Content, target: Content): List<org.skepsun.kototoro.parsers.model.ContentChapter> {
        val dao = database.getHistoryDao()
        if (previous.id == target.id || dao.findIncludingDeleted(target.id) != null) return emptyList()
        val original = dao.find(previous.id) ?: return emptyList()
        return matchingChapters(previous, original.chapterId, target).takeIf { it.size > 1 }.orEmpty()
    }

    suspend fun copyProgress(previous: Content, target: Content, chapterChoice: Long? = null) {
        val chapters = target.chapters.orEmpty()
        if (previous.id == target.id || chapters.isEmpty()) return
        val history = database.getHistoryDao()
        database.withTransaction {
            if (history.findIncludingDeleted(target.id) != null) return@withTransaction
            val old = history.find(previous.id) ?: return@withTransaction
            val candidates = matchingChapters(previous, old.chapterId, target)
            val match = candidates.singleOrNull() ?: candidates.singleOrNull { it.id == chapterChoice } ?: return@withTransaction
            history.upsert(
                old.copy(
                    mangaId = target.id,
                    chapterId = match.id,
                    percent = chapters.indexOf(match).toFloat() / chapters.size,
                    updatedAt = System.currentTimeMillis(),
                    chaptersCount = chapters.size,
                    parentChapterId = null,
                    furthestChapterId = match.id,
                ),
            )
        }
    }

    private fun preferenceKey(details: TrackingSiteItemDetails) =
        "${details.service.id}:${details.contentType}:${details.remoteId}"

    private suspend fun findMatch(repository: ContentRepository, titles: List<String>, year: Int?, remoteId: Long): Content? {
        if (!repository.filterCapabilities.isSearchSupported) return null
        val titleKeys = titles.mapTo(HashSet(), ::normalizeStrictTitleKey).filterTo(HashSet(), String::isNotEmpty)
        val matches = linkedMapOf<Long, Content>()
        val hasReleaseYear = repository.source == AnimeVostSource || repository.source == SameBandSource
        val queries = if (hasReleaseYear) titles.asReversed() else titles
        for (title in queries.take(2)) {
            val results = runCatchingCancellable { repository.getList(0, null, ContentListFilter(query = title)) }
                .getOrDefault(emptyList())
            for (result in results) {
                if (result.cinemaKind() != null) continue
                if (hasReleaseYear && year != null && result.sourceData?.toIntOrNull() != year) continue
                if ((result.altTitles + result.title).any { normalizeStrictTitleKey(it) in titleKeys }) {
                    matches[result.id] = result
                }
            }
            if (hasReleaseYear && year != null && matches.isNotEmpty()) break
        }
        val linkedManga = if (repository.source == MangaDexSource) {
            matches.values.singleOrNull { it.sourceData?.toLongOrNull() == remoteId }
        } else null
        val match = linkedManga ?: matches.values.singleOrNull() ?: return null
        return repository.getDetails(match).takeIf { !it.chapters.isNullOrEmpty() }
    }
}
