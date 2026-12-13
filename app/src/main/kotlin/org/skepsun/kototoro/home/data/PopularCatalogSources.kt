package org.skepsun.kototoro.home.data

import org.skepsun.kototoro.core.video.CinemaKind
import org.skepsun.kototoro.search.discovery.DiscoveryFormat
import org.skepsun.kototoro.search.discovery.DiscoveryTitle
import org.skepsun.kototoro.search.discovery.libraryContent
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
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import org.skepsun.kototoro.core.parser.gutenberg.GutenbergSource
import org.skepsun.kototoro.core.parser.gutenberg.GutenbergRepository
import org.skepsun.kototoro.core.parser.anidub.AniDubSource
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
    private val gutenberg: GutenbergRepository,
    private val tester: dagger.Lazy<org.skepsun.kototoro.settings.sources.test.SourceTester>,
    private val database: MangaDatabase,
    private val observedTracks: org.skepsun.kototoro.search.discovery.ObservedTracks,
) {
    private val preferences = context.getSharedPreferences("popular_catalog_sources", Context.MODE_PRIVATE)

    internal data class Resolution(val matches: List<Content> = emptyList(), val hasSources: Boolean = false, val incomplete: Boolean = false)

    internal fun sourceChanges() = sources.observeCatalogSourceSnapshots()
        .map { rows -> rows.map { it.mangaSource.name }.toSet() }.distinctUntilChanged()

    internal suspend fun resolve(details: TrackingSiteItemDetails): Resolution {
        val type = details.contentType ?: return Resolution()
        val id = org.skepsun.kototoro.details.ui.model.DetailsOrigin.TrackingItem(
            details.service.id.toString(), details.remoteId, details.url, true,
        ).catalogLibraryId()
        return resolve(type, listOfNotNull(details.title, details.altTitle), details.year, details.remoteId,
            id, preferredSource(details), type.name, null, null)
    }

    internal suspend fun bookEdition(id: Long): Content? = withContext(Dispatchers.IO) {
        if (GutenbergSource in sources.getEnabledSources()) gutenberg.edition(id)?.takeIf { !it.chapters.isNullOrEmpty() } else null
    }

    internal suspend fun resolve(title: DiscoveryTitle): Resolution {
        val content = title.libraryContent()
        val format = title.format
        val cinema = when (format) {
            DiscoveryFormat.MOVIES -> CinemaKind.MOVIE
            DiscoveryFormat.SERIES -> CinemaKind.SERIES
            else -> null
        }
        val year = Regex("(?<![0-9])(?:19|20)[0-9]{2}(?![0-9])").find(title.credit)?.value?.toIntOrNull()
        val names = listOf(title.name, title.alternate).flatMap { name ->
            if (cinema == null) listOf(name) else listOf(name, name.replace(Regex("\\s*\\([^)]*\\)\\s*$"), ""))
        }
        return resolve(content.source.getContentType(), names, year, title.trackingId, content.id, null,
            format.name, cinema, GutenbergSource.editionId(title.url).takeIf { format == DiscoveryFormat.BOOKS })
    }

    private suspend fun resolve(type: ContentType, titles: List<String>, year: Int?, remoteId: Long?, shelfId: Long?,
        preferred: String?, formatKey: String, cinema: CinemaKind?, bookId: Long?): Resolution = withContext(Dispatchers.IO) {
        val anime = type == ContentType.VIDEO
        val knownTitles = titles.map(String::trim).filter(String::isNotEmpty).distinct()
        if (knownTitles.isEmpty()) return@withContext Resolution()
        val health = availability.observeHealth().first()
        val formatPreferred = preferences.getString("format:$formatKey", null) ?: preferences.getString("format:${type.name}", null)
        val locale = Locale.getDefault().language
        val eligible = sources.getEnabledSources().asSequence()
            .filter { source -> !source.isNsfw() }
            .filter { source ->
                if (cinema != null && !source.name.startsWith("CLOUDSTREAM_") && source !is StarterSource) return@filter false
                if (source is StarterSource && cinema != CinemaKind.fromSourceData(source.name, null)) return@filter false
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
            .toList()

        val matches = ArrayList<Content>(5)
        var incomplete = false
        val finished = withTimeoutOrNull(35_000L) {
            for (batch in eligible.chunked(5)) {
                val results = coroutineScope {
                    batch.map { source ->
                        async {
                            withTimeoutOrNull(12_000L) {
                                runCatchingCancellable {
                                    val repository = factory.create(source)
                                    when {
                                        source == GutenbergSource && bookId != null -> gutenberg.edition(bookId)
                                        source == AniLibertySource && remoteId != null -> aniLiberty.findRelease(remoteId, knownTitles)
                                            ?: findMatch(repository, knownTitles, year, remoteId, cinema)
                                        else -> findMatch(repository, knownTitles, year, remoteId, cinema)
                                    }
                                }
                            }
                        }
                    }.awaitAll()
                }
                incomplete = incomplete || results.any { it == null || it.isFailure }
                matches += results.mapNotNull { it?.getOrNull()?.takeIf { work -> !work.chapters.isNullOrEmpty() } }
                if (matches.size >= 5) break
            }
            true
        }
        val chosen = matches.take(5)
        if (shelfId != null && anime) chosen.forEach { observedTracks.rememberSource(shelfId, it.id) }
        Resolution(chosen, eligible.isNotEmpty(), incomplete || finished == null)
    }

    internal fun availableEditions(format: DiscoveryFormat) = channelFlow {
        val expectedCinema = when (format) {
            DiscoveryFormat.MOVIES -> CinemaKind.MOVIE
            DiscoveryFormat.SERIES -> CinemaKind.SERIES
            else -> null
        }
        val candidates = sources.getEnabledSources().filter { source ->
            if (source.isNsfw()) return@filter false
            val type = source.getContentType()
            when (format) {
                DiscoveryFormat.ANIME -> type == ContentType.VIDEO && CinemaKind.fromSourceData(source.name, null) == null
                DiscoveryFormat.MOVIES, DiscoveryFormat.SERIES -> type == ContentType.VIDEO &&
                    (source.name.startsWith("CLOUDSTREAM_") || CinemaKind.fromSourceData(source.name, null) == expectedCinema)
                DiscoveryFormat.BOOKS -> type == ContentType.NOVEL && source != org.skepsun.kototoro.core.parser.kakuyomu.KakuyomuSource
                DiscoveryFormat.NOVELS -> type == ContentType.NOVEL && source != GutenbergSource && source !is StarterSource
                DiscoveryFormat.MANGA -> type in setOf(ContentType.MANGA, ContentType.MANHUA, ContentType.MANHWA, ContentType.ONE_SHOT)
            }
        }.distinctBy { it.name }.sortedByDescending { it in builtinCatalogSources || it is StarterSource }
        val slots = Semaphore(3)
        val outcomes = candidates.map { source -> async {
            slots.withPermit {
                withTimeoutOrNull(30_000L) {
                    runCatchingCancellable {
                        val repository = factory.create(source)
                        val listed = repository.getList(0, repository.defaultSortOrder, null)
                        var probeFailed = false
                        val works = mutableListOf<Content>()
                        for (candidate in listed.filter { it.cinemaKind() == expectedCinema }.take(6)) {
                            val details = runCatchingCancellable { repository.getDetails(candidate) }
                                .onFailure { probeFailed = true }.getOrNull() ?: continue
                            val sample = details.chapters?.firstOrNull() ?: continue
                            if (tester.get().checkChapter(sample).status != org.skepsun.kototoro.settings.sources.test.StepStatus.PASS) continue
                            works += details
                            send(source to works.toList())
                            if (works.size == 3) break
                        }
                        works.isNotEmpty() || !probeFailed
                    }.getOrDefault(false)
                } ?: false
            }
        } }.awaitAll()
        if (outcomes.isNotEmpty() && outcomes.none { it }) throw java.io.IOException("Sources unavailable")
    }.flowOn(Dispatchers.IO)

    internal fun setFormatPreference(format: DiscoveryFormat, source: String) {
        preferences.edit().putString("format:${format.name}", source).apply()
    }

    internal suspend fun excerpt(chapter: org.skepsun.kototoro.parsers.model.ContentChapter): String? = withContext(Dispatchers.IO) {
        kotlinx.coroutines.withTimeoutOrNull(12_000L) {
            runCatchingCancellable {
                val html = factory.create(chapter.source).getChapterContent(chapter)?.html.orEmpty()
                if (html.isBlank()) return@runCatchingCancellable null
                val document = org.jsoup.Jsoup.parseBodyFragment(html.take(512_000))
                document.select("script, style, nav, header, footer").remove()
                document.select("p").map { it.text().trim() }.filter { it.isNotEmpty() }.joinToString("\n\n")
                    .ifBlank { document.body().text() }.take(800).trim().takeIf(String::isNotEmpty)
            }.getOrNull()
        }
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

    private suspend fun findMatch(repository: ContentRepository, titles: List<String>, year: Int?, remoteId: Long?, cinema: CinemaKind?): Content? {
        if (!repository.filterCapabilities.isSearchSupported) return null
        val titleKeys = titles.mapTo(HashSet(), ::normalizeStrictTitleKey).filterTo(HashSet(), String::isNotEmpty)
        val matches = linkedMapOf<Long, Content>()
        val hasReleaseYear = repository.source in setOf(AnimeVostSource, SameBandSource, AniDubSource, AniLibertySource)
        val queries = if (hasReleaseYear) titles.asReversed() else titles
        var lookupFailure: Throwable? = null
        for (title in queries.take(2)) {
            val results = runCatchingCancellable { repository.getList(0, null, ContentListFilter(query = title)) }
                .getOrElse { lookupFailure = it; emptyList() }
            for (result in results) {
                if (result.cinemaKind() != cinema) continue
                val resultYear = result.sourceData?.toIntOrNull()
                if (hasReleaseYear && year != null && resultYear != null && resultYear != year) continue
                if ((result.altTitles + result.title).any { normalizeStrictTitleKey(it) in titleKeys }) {
                    matches[result.id] = result
                }
            }
            if (hasReleaseYear && year != null && matches.values.any { it.sourceData?.toIntOrNull() == year }) break
        }
        if (matches.isEmpty()) lookupFailure?.let { throw it }
        val datedMatch = if (hasReleaseYear && year != null) matches.values.singleOrNull { it.sourceData?.toIntOrNull() == year } else null
        val linkedManga = if (remoteId != null && repository.source == MangaDexSource) {
            matches.values.singleOrNull { it.sourceData?.toLongOrNull() == remoteId }
        } else null
        if (cinema != null && year != null) {
            if (matches.size > 4) return null
            val details = matches.values.mapNotNull { candidate ->
                runCatchingCancellable { repository.getDetails(candidate) }.getOrNull()?.takeIf { !it.chapters.isNullOrEmpty() }
            }
            val dated = details.map { work ->
                work to org.skepsun.kototoro.cloudstream.runtime.CloudstreamMetadataCodec.decodeContent(work.sourceData)?.year
            }
            val exact = dated.filter { it.second == year }
            // Two editions with indistinguishable dates stay unresolved.
            return if (exact.isNotEmpty()) exact.singleOrNull()?.first
                else dated.singleOrNull()?.takeIf { it.second == null && matches.size == 1 }?.first
        }
        val match = linkedManga ?: datedMatch ?: matches.values.singleOrNull() ?: return null
        return repository.getDetails(match).takeIf { !it.chapters.isNullOrEmpty() }
    }
}
