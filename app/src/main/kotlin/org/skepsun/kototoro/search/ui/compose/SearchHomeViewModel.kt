package org.skepsun.kototoro.search.ui.compose

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import org.skepsun.kototoro.search.discovery.discoveryKey
import org.skepsun.kototoro.search.discovery.discoveryPicks
import org.skepsun.kototoro.search.discovery.searchRank
import org.skepsun.kototoro.parsers.util.runCatchingCancellable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.flowOn
import org.skepsun.kototoro.search.discovery.libraryContent
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.skepsun.kototoro.core.prefs.AppSettings
import org.skepsun.kototoro.core.prefs.observeAsFlow
import org.skepsun.kototoro.search.discovery.DiscoveryFormat
import org.skepsun.kototoro.search.discovery.DiscoveryTitle
import org.skepsun.kototoro.search.discovery.DiscoveryCatalog
import org.skepsun.kototoro.search.domain.ContentSearchRepository

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
internal class SearchHomeViewModel @Inject constructor(
    val savedSearches: org.skepsun.kototoro.search.discovery.SavedDiscoverySearches,
    private val catalog: DiscoveryCatalog,
    private val sourceLookup: dagger.Lazy<org.skepsun.kototoro.home.data.PopularCatalogSources>,
    private val releaseTester: dagger.Lazy<org.skepsun.kototoro.settings.sources.test.SourceTester>,
    private val observedTracks: org.skepsun.kototoro.search.discovery.ObservedTracks,
    private val tracking: org.skepsun.kototoro.tracking.discovery.domain.TrackingSiteDiscoveryService,
    private val favourites: org.skepsun.kototoro.favourites.domain.FavouritesRepository,
    private val queries: ContentSearchRepository,
    private val settings: AppSettings,
) : ViewModel() {
    val releaseSources get() = sourceLookup.get()
    val chapterTester get() = releaseTester.get()

    private val pages = mutableMapOf<DiscoveryFormat, List<DiscoveryTitle>>()

    suspend fun browse(format: DiscoveryFormat, refresh: Boolean): List<DiscoveryTitle> {
        if (!refresh) pages[format]?.let { return it }
        return catalog.list(format).also { pages[format] = it }
    }

    private val searchPages = android.util.LruCache<Pair<DiscoveryFormat, String>, List<DiscoveryTitle>>(36)

    suspend fun search(format: DiscoveryFormat, query: String): List<DiscoveryTitle> {
        val key = format to query
        val results = searchPages.get(key) ?: catalog.list(format, query).also { searchPages.put(key, it) }
        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { results.map(observedTracks::withLanguages) }
    }

    suspend fun spelling(query: String, formats: List<DiscoveryFormat>, russian: Boolean): String? {
        val text = query.trim()
        val key = text.discoveryKey()
        if (key.length !in 4..55) return null
        fun closest(candidates: List<DiscoveryTitle>) = candidates.asSequence().filter { it.format in formats }
            .filter { it.searchRank(key) == 3 }.map { it.title(russian) }.distinctBy { it.discoveryKey() }.take(2).toList().singleOrNull()
        val cached = searchPages.snapshot().values.flatten() + discoveryPicks
        closest(cached)?.let { return it }
        if (text.length < 5 || text.any(Char::isWhitespace)) return null
        val prefix = text.take((text.length - 2).coerceIn(3, 6))
        val shortlist = if (formats.size == 1) formats else listOf(DiscoveryFormat.ANIME, DiscoveryFormat.MANGA)
        return kotlinx.coroutines.withTimeoutOrNull(5_000L) {
            kotlinx.coroutines.coroutineScope {
                val candidates = shortlist.map { format -> async {
                    runCatchingCancellable { search(format, prefix) }.getOrDefault(emptyList())
                } }.awaitAll().flatten()
                closest(candidates)
            }
        }
    }

    suspend fun streamingServices(id: Long) = catalog.streamingServices(id)

    suspend fun family(work: DiscoveryTitle, expand: Boolean) = catalog.family(work, expand)

    suspend fun editionCredits(rows: List<org.skepsun.kototoro.search.discovery.RelatedEdition>) = catalog.credits(rows)

    suspend fun fanfiction(filter: org.skepsun.kototoro.search.discovery.FanfictionFilter) = catalog.fanfiction(filter)

    suspend fun people(query: String, type: org.skepsun.kototoro.tracking.discovery.domain.EntityType) =
        kotlinx.coroutines.withTimeout(12_000L) {
            tracking.searchEntities(org.skepsun.kototoro.scrobbling.common.domain.model.ScrobblerService.SHIKIMORI, type, query)
        }

    fun shelves(titles: List<DiscoveryTitle>) = favourites.observeFavouriteBadgeChanges().onStart { emit(Unit) }
        .mapLatest {
            val indexed = titles.associateWith { it.libraryContent() }
            val names = favourites.getCategoryTitles(indexed.values.map { it.id })
            indexed.mapValues { (_, content) -> names[content.id to content.source.name].orEmpty() }
        }.flowOn(kotlinx.coroutines.Dispatchers.IO)

    val recent = settings.observeAsFlow(AppSettings.KEY_INCOGNITO_MODE) { isIncognitoModeEnabled }
        .flatMapLatest { if (it) flowOf(emptyList()) else queries.observeRecentQueries(8) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun record(query: String) {
        if (!settings.isIncognitoModeEnabled) queries.saveSearchQuery(query)
    }

    fun forget(query: String) { viewModelScope.launch { queries.deleteSearchQuery(query) } }
}
