package org.skepsun.kototoro.search.ui.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import org.skepsun.kototoro.core.ui.home.HomeMediaKind
import org.skepsun.kototoro.core.ui.home.MediaCatalogShelf
import org.skepsun.kototoro.core.ui.home.MediaHomePopularSection
import org.skepsun.kototoro.core.ui.home.MediaHomePopularTitle
import org.skepsun.kototoro.home.data.PopularCatalog
import org.skepsun.kototoro.tracking.discovery.domain.TrackingSiteItem

@Composable
internal fun CatalogSearchShelf(
    catalog: PopularCatalog,
    titles: List<TrackingSiteItem>,
    onOpenTitle: (TrackingSiteItem) -> Unit,
    onOpenCatalog: (() -> Unit)? = null,
    loading: Boolean = false,
    failed: Boolean = false,
    onRetry: () -> Unit = {},
    enabled: Boolean = true,
) {
    val kind = if (catalog == PopularCatalog.ANIME) HomeMediaKind.ANIME else HomeMediaKind.MANGA
    val items = remember(titles) {
        titles.map { MediaHomePopularTitle(it.remoteId, it.title, it.coverUrl) }
    }
    MediaCatalogShelf(
        section = MediaHomePopularSection(kind, kind.labelKey, items, loading, failed),
        enabled = enabled,
        onOpenCatalog = onOpenCatalog?.let { open -> { _ -> open() } },
        onOpenTitle = { _, id -> titles.firstOrNull { it.remoteId == id }?.let(onOpenTitle) },
        onRetry = { onRetry() },
        cover = { title, modifier ->
            Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh), contentAlignment = Alignment.Center) {
                if (title.coverUrl == null) {
                    Text(title.title.take(1), style = MaterialTheme.typography.titleLarge)
                } else {
                    AsyncImage(title.coverUrl, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                }
            }
        },
    )
}
