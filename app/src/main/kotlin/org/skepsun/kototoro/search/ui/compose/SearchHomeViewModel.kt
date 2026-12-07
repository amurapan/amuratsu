package org.skepsun.kototoro.search.ui.compose

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.skepsun.kototoro.core.prefs.AppSettings
import org.skepsun.kototoro.core.prefs.observeAsFlow
import org.skepsun.kototoro.search.discovery.DiscoveryFormat
import org.skepsun.kototoro.search.discovery.DiscoveryTitle
import org.skepsun.kototoro.search.discovery.DiscoveryCatalog
import org.skepsun.kototoro.search.domain.ContentSearchRepository

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
internal class SearchHomeViewModel @Inject constructor(
    val savedSearches: org.skepsun.kototoro.search.discovery.SavedDiscoverySearches,
    private val catalog: DiscoveryCatalog,
    private val queries: ContentSearchRepository,
    private val settings: AppSettings,
) : ViewModel() {
    private val pages = mutableMapOf<DiscoveryFormat, List<DiscoveryTitle>>()

    suspend fun browse(format: DiscoveryFormat, refresh: Boolean): List<DiscoveryTitle> {
        if (!refresh) pages[format]?.let { return it }
        return catalog.list(format).also { pages[format] = it }
    }

    val recent = settings.observeAsFlow(AppSettings.KEY_INCOGNITO_MODE) { isIncognitoModeEnabled }
        .flatMapLatest { if (it) flowOf(emptyList()) else queries.observeRecentQueries(8) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun record(query: String) {
        if (!settings.isIncognitoModeEnabled) queries.saveSearchQuery(query)
    }

    fun forget(query: String) { viewModelScope.launch { queries.deleteSearchQuery(query) } }
}
