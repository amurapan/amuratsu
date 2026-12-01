package org.skepsun.kototoro.home.data

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import org.skepsun.kototoro.R
import org.skepsun.kototoro.scrobbling.common.domain.model.ScrobblerService
import org.skepsun.kototoro.tracking.discovery.data.TrackingSiteCacheRepository
import org.skepsun.kototoro.tracking.discovery.domain.TrackingSiteCatalog
import org.skepsun.kototoro.tracking.discovery.domain.TrackingSiteDiscoveryService
import org.skepsun.kototoro.tracking.discovery.domain.TrackingSiteItem

internal enum class PopularCatalog(val category: String, val titleRes: Int, val titleKey: String) {
    ANIME("shiki_anime_popular", R.string.home_popular_anime, "home_popular_anime"),
    MANGA("shiki_manga_popular", R.string.home_popular_manga, "home_popular_manga"),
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
