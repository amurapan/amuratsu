package org.skepsun.kototoro.search.ui.compose

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.skepsun.kototoro.R
import org.skepsun.kototoro.home.data.PopularCatalog
import org.skepsun.kototoro.home.data.popularCatalogs
import org.skepsun.kototoro.main.ui.navigation3.LocalMainTabActive
import org.skepsun.kototoro.search.domain.ALL_SEARCH_CONTENT_KINDS
import org.skepsun.kototoro.search.domain.ALL_SOURCE_TYPES
import org.skepsun.kototoro.search.domain.SearchContentKind
import org.skepsun.kototoro.search.domain.SearchKind
import org.skepsun.kototoro.search.domain.searchContentKindsFromNames
import org.skepsun.kototoro.tracking.discovery.domain.TrackingSiteItem

@Composable
internal fun SearchHomeRoute(
    contentPadding: PaddingValues,
    onSearch: (SearchNavigationRequest) -> Unit,
    onOpenCatalog: (PopularCatalog) -> Unit,
    onOpenCatalogTitle: (TrackingSiteItem) -> Unit,
    initialContentKinds: Set<SearchContentKind> = ALL_SEARCH_CONTENT_KINDS,
    focusOnOpen: Boolean = false,
    viewModel: SearchHomeViewModel = hiltViewModel(),
) {
    var query by rememberSaveable { mutableStateOf("") }
    val initialNames = initialContentKinds.map { it.name }
    var mediaNames by key(initialNames) {
        rememberSaveable { mutableStateOf(initialNames) }
    }
    val kinds = searchContentKindsFromNames(mediaNames) ?: ALL_SEARCH_CONTENT_KINDS
    val keyboard = LocalSoftwareKeyboardController.current
    val mainTabActive = LocalMainTabActive.current
    val focus = remember { FocusRequester() }
    val recommendations by viewModel.recommendations.collectAsStateWithLifecycle()
    val selectedCatalogs = kinds.popularCatalogs()
    LaunchedEffect(focusOnOpen, mainTabActive) {
        if (focusOnOpen && mainTabActive) {
            withFrameNanos { }
            focus.requestFocus()
            withFrameNanos { }
            keyboard?.show()
        }
    }
    fun submit() {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        keyboard?.hide()
        onSearch(
            SearchNavigationRequest(
                query = trimmed,
                kind = SearchKind.SIMPLE,
                sourceTypes = ALL_SOURCE_TYPES,
                contentKinds = kinds,
                advancedQuery = null,
                pinnedOnly = false,
                hideEmpty = false,
                requestId = System.nanoTime(),
            ),
        )
    }
    Box(Modifier.fillMaxSize().padding(contentPadding), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 720.dp).fillMaxSize().padding(top = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                    .focusProperties { canFocus = mainTabActive }.focusRequester(focus)
                    .testTag("global-search-query"),
                label = {
                    Text(stringResource(when (kinds.singleOrNull()) {
                        SearchContentKind.MOVIE -> R.string.cinema_search_movies
                        SearchContentKind.SERIES -> R.string.cinema_search_series
                        null -> R.string.search_all_media
                        else -> R.string.media_search_hint
                    }))
                },
                trailingIcon = {
                    IconButton(onClick = ::submit, enabled = query.isNotBlank(),
                        modifier = Modifier.testTag("global-search-submit")) {
                        Icon(Icons.Default.Search, contentDescription = stringResource(R.string.search))
                    }
                },
                shape = RoundedCornerShape(24.dp),
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { submit() }),
            )
            SearchMediaChips(kinds, { mediaNames = it.map { kind -> kind.name } }, Modifier.padding(horizontal = 16.dp))
            if (selectedCatalogs.isNotEmpty()) {
                LazyColumn(
                    Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    item(key = "recommendations") {
                        Text(stringResource(R.string.media_home_recommendations), style = MaterialTheme.typography.titleLarge)
                    }
                    selectedCatalogs.forEach { catalog ->
                        item(key = catalog.name, contentType = "catalog_shelf") {
                            val preview = recommendations.getValue(catalog)
                            CatalogSearchShelf(
                                catalog = catalog,
                                titles = preview.items.take(12),
                                onOpenTitle = onOpenCatalogTitle,
                                onOpenCatalog = { onOpenCatalog(catalog) },
                                loading = preview.loading,
                                failed = preview.failed,
                                onRetry = viewModel::retry,
                                enabled = mainTabActive,
                            )
                        }
                    }
                }
            }
        }
    }
}
