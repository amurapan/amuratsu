package org.skepsun.kototoro.home.data

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import org.skepsun.kototoro.R
import org.skepsun.kototoro.parsers.model.ContentType
import org.skepsun.kototoro.parsers.util.runCatchingCancellable
import org.skepsun.kototoro.scrobbling.common.domain.model.ScrobblerService
import org.skepsun.kototoro.search.domain.SearchContentKind
import org.skepsun.kototoro.tracking.discovery.data.TrackingSiteCacheRepository
import org.skepsun.kototoro.tracking.discovery.domain.TrackingSiteCatalog
import org.skepsun.kototoro.tracking.discovery.domain.TrackingSiteDiscoveryService
import org.skepsun.kototoro.tracking.discovery.domain.TrackingSiteItem
import org.skepsun.kototoro.tracking.discovery.domain.normalizeStrictTitleKey

internal enum class PopularCatalog(
    val category: String,
    val titleRes: Int,
    val titleKey: String,
    val contentType: ContentType,
) {
    ANIME("shiki_anime_popular", R.string.home_popular_anime, "home_popular_anime", ContentType.VIDEO),
    MANGA("shiki_manga_popular", R.string.home_popular_manga, "home_popular_manga", ContentType.MANGA),
}

internal fun Set<SearchContentKind>.popularCatalogs(): List<PopularCatalog> = buildList {
    if (SearchContentKind.VIDEO in this@popularCatalogs) add(PopularCatalog.ANIME)
    if (SearchContentKind.MANGA in this@popularCatalogs) add(PopularCatalog.MANGA)
}

internal data class PopularCatalogPreview(
    val items: List<TrackingSiteItem> = emptyList(),
    val loading: Boolean = true,
    val failed: Boolean = false,
)

@Singleton
class PopularCatalogRepository @Inject constructor(
    private val discovery: TrackingSiteDiscoveryService,
    private val cache: TrackingSiteCacheRepository,
) {
    internal suspend fun search(query: String, catalogs: List<PopularCatalog>): Map<PopularCatalog, List<TrackingSiteItem>> =
        coroutineScope {
            catalogs.map { catalog ->
                async {
                    catalog to runCatchingCancellable {
                        discovery.search(
                            TrackingSiteCatalog(
                                service = ScrobblerService.SHIKIMORI,
                                contentType = catalog.contentType,
                                query = query,
                            ),
                        ).filter { it.url != null }.distinctBy { it.remoteId }
                    }.getOrDefault(emptyList()).let { results ->
                        val key = normalizeStrictTitleKey(query)
                        results.filter { item ->
                            listOfNotNull(item.title, item.altTitle, item.primaryTitle, item.secondaryTitle)
                                .any { normalizeStrictTitleKey(it).contains(key) }
                        }.ifEmpty { results }
                    }
                }
            }.awaitAll().toMap().filterValues { it.isNotEmpty() }
        }

    internal fun preview(catalog: PopularCatalog, refresh: Boolean): Flow<PopularCatalogPreview> = flow {
        val fresh = cache.readCategoryCache(ScrobblerService.SHIKIMORI, catalog.category).orEmpty()
        val cached = fresh.ifEmpty {
            cache.readCategoryCache(ScrobblerService.SHIKIMORI, catalog.category, allowStale = true).orEmpty()
        }
        if (cached.isNotEmpty()) {
            emit(PopularCatalogPreview(items = cached, loading = false))
            if (fresh.isNotEmpty() && !refresh) return@flow
        }
        val items = try {
            discovery.getTrending(
                TrackingSiteCatalog(service = ScrobblerService.SHIKIMORI, category = catalog.category),
            ).filter { it.url?.startsWith("https://") == true }.distinctBy { it.remoteId }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            emptyList()
        }
        if (items.isNotEmpty()) {
            cache.saveCategoryCache(ScrobblerService.SHIKIMORI, catalog.category, items)
        }
        emit(PopularCatalogPreview(items = items.ifEmpty { cached }, loading = false, failed = items.isEmpty()))
    }.flowOn(Dispatchers.IO)
}
