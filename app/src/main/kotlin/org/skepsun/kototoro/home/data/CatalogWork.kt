package org.skepsun.kototoro.home.data

import org.skepsun.kototoro.details.ui.model.DetailsOrigin
import org.skepsun.kototoro.parsers.model.ContentSource
import org.skepsun.kototoro.parsers.model.ContentType
import org.skepsun.kototoro.scrobbling.common.domain.model.ScrobblerService

internal enum class CatalogWorkSource(override val contentType: ContentType, val path: String) : ContentSource {
    CATALOG_ANIME(ContentType.VIDEO, "animes"),
    CATALOG_MANGA(ContentType.MANGA, "mangas"),
    ;

    override val locale = ""
}

private const val ID_BASE = 7_150_000_000_000L
private const val MEDIA_RANGE = 1_000_000_000L

internal fun DetailsOrigin.TrackingItem.catalogLibraryId(): Long? {
    if (!popularCatalog || serviceId != ScrobblerService.SHIKIMORI.id.toString()) return null
    if (remoteId !in 1L until MEDIA_RANGE) return null
    val source = CatalogWorkSource.entries.firstOrNull { url?.contains("/${it.path}/") == true } ?: return null
    return ID_BASE + source.ordinal * MEDIA_RANGE + remoteId
}

internal fun catalogLibrarySource(id: Long): CatalogWorkSource? {
    val offset = id - ID_BASE
    if (offset <= 0 || offset >= CatalogWorkSource.entries.size * MEDIA_RANGE || offset % MEDIA_RANGE == 0L) return null
    return CatalogWorkSource.entries[(offset / MEDIA_RANGE).toInt()]
}

internal fun catalogLibraryOrigin(id: Long): DetailsOrigin.TrackingItem? {
    val source = catalogLibrarySource(id) ?: return null
    val remoteId = (id - ID_BASE) % MEDIA_RANGE
    return DetailsOrigin.TrackingItem(
        serviceId = ScrobblerService.SHIKIMORI.id.toString(),
        remoteId = remoteId,
        url = "https://shikimori.io/${source.path}/$remoteId",
        popularCatalog = true,
    )
}
