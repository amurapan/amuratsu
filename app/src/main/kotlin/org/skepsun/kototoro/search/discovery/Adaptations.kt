package org.skepsun.kototoro.search.discovery

internal data class RelatedEdition(val title: DiscoveryTitle, val relationship: String, val date: String) {
    val order get() = when (relationship.lowercase()) {
        "prequel" -> 0
        "sequel" -> 2
        "spin-off", "side story", "summary" -> 3
        else -> 1
    }
}

internal data class Continuation(val lastEpisode: Int, val part: Int, val volume: Int)

internal fun DiscoveryTitle.continuation() = if (format != DiscoveryFormat.ANIME) null else when (trackingId) {
    39468L -> Continuation(14, 2, 1)
    40815L -> Continuation(12, 2, 3)
    42429L -> Continuation(10, 3, 1)
    else -> null
}
