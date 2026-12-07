package org.skepsun.kototoro.search.discovery

import org.skepsun.kototoro.R
import org.skepsun.kototoro.search.domain.SearchContentKind

internal enum class DiscoveryFormat(val label: Int, val art: Int, val scope: SearchContentKind, val provider: String) {
    ANIME(R.string.discovery_anime, R.drawable.discover_anime, SearchContentKind.VIDEO, "Shikimori"),
    MANGA(R.string.content_type_manga, R.drawable.discover_manga, SearchContentKind.MANGA, "Shikimori"),
    NOVELS(R.string.discovery_novels, R.drawable.discover_novels, SearchContentKind.LIGHT_NOVEL, "Shikimori"),
    BOOKS(R.string.media_books, R.drawable.discover_books, SearchContentKind.NOVEL, "Project Gutenberg"),
    MOVIES(R.string.cinema_movies, R.drawable.discover_movies, SearchContentKind.MOVIE, "Apple TV · US"),
    SERIES(R.string.cinema_series, R.drawable.discover_series, SearchContentKind.SERIES, "TVmaze"),
}

internal data class DiscoveryTitle(
    val format: DiscoveryFormat,
    val name: String,
    val alternate: String = "",
    val credit: String = "",
    val cover: String? = null,
    val url: String? = null,
    val genres: List<String> = emptyList(),
    val trackingId: Long? = null,
    val minutes: Int? = null,
    val words: Int? = null,
    val textLanguages: List<String> = emptyList(),
    val audioLanguages: List<String> = emptyList(),
    val subtitleLanguages: List<String> = emptyList(),
    val isAudiobook: Boolean = false,
) {
    fun title(russian: Boolean) = if (russian) alternate.ifBlank { name } else name

    fun matches(query: String) = searchRank(query.discoveryKey()) < 5
}
