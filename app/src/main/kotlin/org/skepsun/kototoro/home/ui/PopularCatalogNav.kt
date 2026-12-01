package org.skepsun.kototoro.home.ui

import org.skepsun.kototoro.core.nav.AppRouter
import org.skepsun.kototoro.home.data.PopularCatalog
import org.skepsun.kototoro.scrobbling.common.domain.model.ScrobblerService
import org.skepsun.kototoro.tracking.discovery.domain.TrackingSiteItem

internal fun AppRouter.openPopularCatalog(catalog: PopularCatalog) {
    openTrackingDiscoveryCategory(ScrobblerService.SHIKIMORI, catalog.category, catalog.titleRes, popularCatalog = true)
}

internal fun AppRouter.openPopularCatalogTitle(item: TrackingSiteItem) {
    openTrackingSiteDetails(item.service, item.remoteId, item.url, popularCatalog = true)
}
