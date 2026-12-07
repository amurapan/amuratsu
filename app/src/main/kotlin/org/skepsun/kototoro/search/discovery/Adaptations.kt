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

internal data class FamilyEditions(
    val root: DiscoveryTitle,
    val editions: List<RelatedEdition>,
    val before: Set<Pair<String, String>>,
) {
    // Only prequel/sequel edges define story order. Keep disconnected works in release order.
    fun ordered(byDate: Boolean): List<RelatedEdition> {
        val published = compareBy<RelatedEdition> { it.date.isEmpty() }.thenBy { it.date }.thenBy { it.title.name }
        if (byDate) return editions.sortedWith(published)
        val rootKey = root.url ?: root.name
        val nodes = (editions + RelatedEdition(root, "", root.credit)).distinctBy { it.title.url ?: it.title.name }
            .sortedWith(compareBy<RelatedEdition> { it.order == 3 }.then(published)).toMutableList()
        val pending = nodes.mapTo(hashSetOf()) { it.title.url ?: it.title.name }
        return buildList {
            while (nodes.isNotEmpty()) {
                val next = nodes.indexOfFirst { candidate ->
                    val key = candidate.title.url ?: candidate.title.name
                    before.none { (from, to) -> to == key && from in pending }
                }.coerceAtLeast(0)
                val row = nodes.removeAt(next)
                val key = row.title.url ?: row.title.name
                pending.remove(key)
                if (key != rootKey) add(row)
            }
        }
    }
}
