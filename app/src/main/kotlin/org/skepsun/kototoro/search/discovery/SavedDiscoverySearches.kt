package org.skepsun.kototoro.search.discovery

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal data class SavedDiscoverySearch(val query: String, val format: DiscoveryFormat?) {
    internal val key get() = format?.name.orEmpty() + "\n" + query
}

@Singleton
internal class SavedDiscoverySearches @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("discovery_searches", Context.MODE_PRIVATE)
    private val saved = MutableStateFlow(prefs.getStringSet("queries", emptySet()).orEmpty().mapNotNull { key ->
        val query = key.substringAfter('\n', "").takeIf(String::isNotBlank) ?: return@mapNotNull null
        val type = DiscoveryFormat.entries.find { it.name == key.substringBefore('\n') }
        SavedDiscoverySearch(query, type)
    }.sortedBy { it.query.lowercase() })
    val searches = saved.asStateFlow()

    @Synchronized
    fun toggle(search: SavedDiscoverySearch) {
        val next = if (search in saved.value) saved.value - search else (saved.value + search).sortedBy { it.query.lowercase() }
        prefs.edit().putStringSet("queries", next.mapTo(mutableSetOf()) { it.key }).apply()
        saved.value = next
    }
}
