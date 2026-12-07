package org.skepsun.kototoro.search.discovery

import org.skepsun.kototoro.details.ui.model.DetailsOrigin
import org.skepsun.kototoro.home.data.catalogLibraryId
import org.skepsun.kototoro.home.data.catalogLibrarySource
import org.skepsun.kototoro.parsers.model.Content
import org.skepsun.kototoro.parsers.model.ContentSource
import org.skepsun.kototoro.parsers.model.ContentType
import org.skepsun.kototoro.scrobbling.common.domain.model.ScrobblerService
import java.nio.ByteBuffer
import java.security.MessageDigest

internal enum class DiscoveryShelfSource(val format: DiscoveryFormat, override val contentType: ContentType) : ContentSource {
    AMURATSU_INDEX_ANIME(DiscoveryFormat.ANIME, ContentType.VIDEO),
    AMURATSU_INDEX_MANGA(DiscoveryFormat.MANGA, ContentType.MANGA),
    AMURATSU_INDEX_NOVELS(DiscoveryFormat.NOVELS, ContentType.NOVEL),
    AMURATSU_INDEX_BOOKS(DiscoveryFormat.BOOKS, ContentType.NOVEL),
    AMURATSU_INDEX_MOVIES(DiscoveryFormat.MOVIES, ContentType.VIDEO),
    AMURATSU_INDEX_SERIES(DiscoveryFormat.SERIES, ContentType.VIDEO);

    override val locale = ""
}

internal fun DiscoveryTitle.libraryContent(): Content {
    val nativeId = trackingId?.takeIf { format in setOf(DiscoveryFormat.ANIME, DiscoveryFormat.MANGA) }?.let { id ->
        DetailsOrigin.TrackingItem(ScrobblerService.SHIKIMORI.id.toString(), id, url, true).catalogLibraryId()
    }
    val identity = format.name + "/" + (url ?: name)
    val id = nativeId ?: ByteBuffer.wrap(MessageDigest.getInstance("SHA-256").digest(identity.toByteArray())).long
    return Content(
        id = id, title = name, altTitles = setOf(alternate).filter(String::isNotBlank).toSet(),
        url = url.orEmpty(), publicUrl = url.orEmpty(), rating = 0f, contentRating = null,
        coverUrl = cover, largeCoverUrl = cover, tags = emptySet(), state = null, authors = emptySet(),
        description = credit, chapters = null,
        source = nativeId?.let(::catalogLibrarySource) ?: DiscoveryShelfSource.entries.first { it.format == format },
    )
}

internal fun Content.discoveryTitle(): DiscoveryTitle? {
    val format = DiscoveryShelfSource.entries.find { it.name == source.name }?.format ?: return null
    return DiscoveryTitle(format, title, altTitles.firstOrNull().orEmpty(), credit = description.orEmpty(),
        cover = coverUrl, url = publicUrl.takeIf(String::isNotBlank), trackingId = if (format == DiscoveryFormat.NOVELS) {
            runCatching { java.net.URI(publicUrl) }.getOrNull()?.takeIf { it.host in setOf("shikimori.io", "shikimori.one") }
                ?.path?.let { Regex("^/ranobe/[a-z]?([0-9]+)(?:-|/|$)").find(it)?.groupValues?.get(1)?.toLongOrNull() }
        } else null)
}
