package org.skepsun.kototoro.search.ui.compose

import org.skepsun.kototoro.core.model.cinemaKind
import org.skepsun.kototoro.core.video.CinemaKind

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.first
import org.skepsun.kototoro.R
import org.skepsun.kototoro.core.jsonsource.SourceType
import org.skepsun.kototoro.core.model.UnknownContentSource
import org.skepsun.kototoro.core.model.getSummary
import org.skepsun.kototoro.core.model.getTitle
import org.skepsun.kototoro.core.model.isLocal
import org.skepsun.kototoro.core.prefs.AppSettings
import org.skepsun.kototoro.core.prefs.observeAsState
import org.skepsun.kototoro.core.ui.adaptive.TvTextButton
import org.skepsun.kototoro.core.ui.adaptive.tvIconButtonRing
import org.skepsun.kototoro.core.ui.buttons.Button
import org.skepsun.kototoro.core.ui.buttons.FilledIconButton
import org.skepsun.kototoro.core.ui.buttons.IconButton
import org.skepsun.kototoro.core.ui.compose.CompactPosterCardStyle
import org.skepsun.kototoro.core.ui.compose.HorizontalRailAnimatedVisibility
import org.skepsun.kototoro.core.ui.compose.rememberHorizontalRailScrollIntensity
import org.skepsun.kototoro.core.ui.compose.rememberRailAnimationFactor
import org.skepsun.kototoro.core.ui.compose.performSelectionHapticFeedback
import org.skepsun.kototoro.core.ui.adaptive.LocalUiPresentationConfig
import org.skepsun.kototoro.core.ui.adaptive.tvFocusable
import org.skepsun.kototoro.core.ui.adaptive.tvTextInputFocusEscape
import org.skepsun.kototoro.core.ui.progress.CircularProgressIndicator
import org.skepsun.kototoro.core.ui.progress.LinearProgressIndicator
import org.skepsun.kototoro.core.util.ext.getDisplayMessage
import org.skepsun.kototoro.explore.data.SourcePreset
import org.skepsun.kototoro.list.ui.compose.ContentCardUiPrefs
import org.skepsun.kototoro.list.ui.compose.KototoroContentCard
import org.skepsun.kototoro.list.ui.compose.KototoroSelectionTopBar
import org.skepsun.kototoro.list.ui.compose.SelectionAction
import org.skepsun.kototoro.list.ui.compose.contentListSharedElementKey
import org.skepsun.kototoro.list.ui.model.ButtonFooter
import org.skepsun.kototoro.list.ui.model.ContentListModel
import org.skepsun.kototoro.list.ui.model.EmptyState
import org.skepsun.kototoro.list.ui.model.ListModel
import org.skepsun.kototoro.list.ui.model.LoadingFooter
import org.skepsun.kototoro.list.ui.model.LoadingState
import org.skepsun.kototoro.parsers.model.Content
import org.skepsun.kototoro.parsers.model.ContentSource
import org.skepsun.kototoro.search.domain.ALL_SEARCH_CONTENT_KINDS
import org.skepsun.kototoro.search.domain.ALL_SOURCE_TYPES
import org.skepsun.kototoro.search.domain.SEARCH_CONTENT_KIND_OPTIONS
import org.skepsun.kototoro.search.domain.SOURCE_TYPE_OPTIONS
import org.skepsun.kototoro.search.domain.AdvancedSearchParams
import org.skepsun.kototoro.search.domain.SearchContentKind
import org.skepsun.kototoro.search.domain.matches
import org.skepsun.kototoro.search.domain.SearchKind
import org.skepsun.kototoro.main.ui.compose.SearchFilterSheet
import org.skepsun.kototoro.search.ui.multi.SearchResultsListModel
import org.skepsun.kototoro.search.ui.multi.SearchViewModel
import org.skepsun.kototoro.search.ui.multi.SearchResultsState
import org.skepsun.kototoro.search.ui.multi.sectionKey
import org.skepsun.kototoro.search.ui.multi.sourceVariantKey

private data class SearchPreparedItems(
    val sections: List<SearchResultsListModel>,
    val supplementaryItems: List<ListModel>,
)

private val SearchFixedCardWidth = 108.dp
private val SearchFixedCardHeight = SearchFixedCardWidth / 0.7f
private val SearchFixedCardCornerRadius = 14.dp

// Five posters per 1920px row (24dp shelf padding + 16dp gaps). The phone-sized 108dp thumbnail reads
// as a stamp from the couch, so the TV shelf gets its own card instead of scaling the shared style.
private val SearchTvCardWidth = 174.dp
private val SearchTvCardHeight = SearchTvCardWidth / 0.7f
private val SearchTvCardCornerRadius = 16.dp

private fun fixedSearchPosterCardStyle(isTv: Boolean = false): CompactPosterCardStyle {
    return if (isTv) {
        CompactPosterCardStyle(
            itemWidth = SearchTvCardWidth,
            posterHeight = SearchTvCardHeight,
            cornerRadius = SearchTvCardCornerRadius,
        )
    } else {
        CompactPosterCardStyle(
            itemWidth = SearchFixedCardWidth,
            posterHeight = SearchFixedCardHeight,
            cornerRadius = SearchFixedCardCornerRadius,
        )
    }
}

@Immutable
private data class SearchResultsScreenPrefs(
    val cardUiPrefs: ContentCardUiPrefs,
)

private fun prepareSearchItems(items: List<ListModel>): SearchPreparedItems {
    val sections = ArrayList<SearchResultsListModel>()
    val supplementaryItems = ArrayList<ListModel>()
    items.forEach { item ->
        if (item is SearchResultsListModel) {
            sections += item
        } else {
            supplementaryItems += item
        }
    }
    return SearchPreparedItems(
        sections = sections,
        supplementaryItems = supplementaryItems,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchResultsRoute(
    viewModel: SearchViewModel,
    onBackClick: () -> Unit,
    catalogRouter: org.skepsun.kototoro.core.nav.AppRouter,
    onOpenCatalogTitle: (org.skepsun.kototoro.tracking.discovery.domain.TrackingSiteItem) -> Unit,
    onOpenContent: (Content, String?) -> Unit,
    onPickContent: (Content) -> Unit,
    onOpenSourceResults: (SearchResultsListModel) -> Unit,
    onOpenFavouriteCategory: (org.skepsun.kototoro.favourites.domain.FavouriteSearchMatch, String) -> Unit,
    onManageLanguagePresets: () -> Unit,
    onOpenGlobalTagBlacklist: () -> Unit,
    onSubmitSearch: (
        query: String,
        kind: SearchKind,
        sourceTypes: Set<SourceType>,
        contentKinds: Set<SearchContentKind>,
        advancedQuery: AdvancedSearchParams?,
        pinnedOnly: Boolean,
        hideEmpty: Boolean,
    ) -> Unit,
    onShareSelection: (Set<Content>) -> Unit,
    onSaveSelection: (Set<Content>) -> Unit,
    onFavouriteSelection: (Set<Content>) -> Unit,
    isPickMode: Boolean,
    includeCatalogs: Boolean = true,
) {
    val listModels by viewModel.list.collectAsStateWithLifecycle()
    val catalogMatches = if (isPickMode || !includeCatalogs) emptyMap() else viewModel.catalogMatches.collectAsStateWithLifecycle().value
    val otherCatalogs = if (isPickMode || !includeCatalogs) emptyMap() else viewModel.otherCatalogs.collectAsStateWithLifecycle().value
    var catalogPreview by remember { mutableStateOf<org.skepsun.kototoro.search.discovery.DiscoveryTitle?>(null) }
    catalogPreview?.let { title ->
        DiscoveryTitleSheet(title, catalogRouter, { catalogPreview = null }, { text, format ->
            catalogPreview = null
            onSubmitSearch(text, SearchKind.SIMPLE, ALL_SOURCE_TYPES, setOf(format.scope), null, false, true)
        })
    }
    val titleGroups by viewModel.titleGroups.collectAsStateWithLifecycle()
    val searchState by viewModel.searchState.collectAsStateWithLifecycle()
    val filters by viewModel.filters.collectAsStateWithLifecycle()
    val languagePresets by viewModel.languagePresets.collectAsStateWithLifecycle()
    val globalTagBlacklist by viewModel.globalTagBlacklist.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val favouriteMatches by viewModel.favouriteMatches.collectAsStateWithLifecycle()
    LaunchedEffect(favouriteMatches) {
        favouriteMatches?.singleOrNull()?.let { match ->
            viewModel.dismissFavouriteCategories()
            onOpenFavouriteCategory(match, viewModel.query)
        }
    }
    favouriteMatches?.takeUnless { it.size == 1 }?.let { matches ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = viewModel::dismissFavouriteCategories,
            title = { Text(stringResource(R.string.favourites)) },
            text = {
                androidx.compose.foundation.lazy.LazyColumn {
                    if (matches.isEmpty()) item { Text(stringResource(R.string.nothing_found)) }
                    items(matches.size) { index ->
                        val match = matches[index]
                        org.skepsun.kototoro.core.ui.buttons.TextButton(onClick = {
                            viewModel.dismissFavouriteCategories()
                            onOpenFavouriteCategory(match, viewModel.query)
                        }) {
                            Text(stringResource(R.string.favourite_search_category, match.category.title, match.mangaIds.size))
                        }
                    }
                }
            },
            confirmButton = {
                org.skepsun.kototoro.core.ui.buttons.TextButton(onClick = viewModel::dismissFavouriteCategories) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
        )
    }
    val settings = remember(context.applicationContext) { AppSettings(context.applicationContext) }
    val screenPrefs by settings.observeAsState(
        AppSettings.KEY_BADGES_TOP_LEFT,
        AppSettings.KEY_BADGES_TOP_RIGHT,
        AppSettings.KEY_BADGES_BOTTOM_LEFT,
        AppSettings.KEY_BADGES_BOTTOM_RIGHT,
        AppSettings.KEY_CARD_PROGRESS_STYLE,
    ) {
        SearchResultsScreenPrefs(
            cardUiPrefs = ContentCardUiPrefs(
                badgesTopLeft = badgesTopLeft,
                badgesTopRight = badgesTopRight,
                badgesBottomLeft = badgesBottomLeft,
                badgesBottomRight = badgesBottomRight,
                cardProgressStyle = cardProgressStyle,
            ),
        )
    }
    val cardUiPrefs = screenPrefs.cardUiPrefs
    val isTvPresentation = LocalUiPresentationConfig.current.isTv
    val posterStyle = remember(isTvPresentation) { fixedSearchPosterCardStyle(isTvPresentation) }

    var query by rememberSaveable { mutableStateOf(viewModel.query) }
    var advancedTitle by rememberSaveable { mutableStateOf(viewModel.advancedQuery?.title.orEmpty()) }
    var advancedTags by rememberSaveable { mutableStateOf(viewModel.advancedQuery?.tags.orEmpty()) }
    var advancedAuthor by rememberSaveable { mutableStateOf(viewModel.advancedQuery?.author.orEmpty()) }
    var isAdvancedExpanded by rememberSaveable {
        mutableStateOf(
            viewModel.kind == SearchKind.ADVANCED ||
                advancedTitle.isNotBlank() ||
                advancedTags.isNotBlank() ||
                advancedAuthor.isNotBlank(),
        )
    }
    var showOptionsSheet by remember { mutableStateOf(false) }
    val selectedSourceTypes = filters.sourceTypes
    val selectedContentKinds = filters.contentKinds
    val pinnedOnly = filters.pinnedOnly
    val hideEmpty = filters.hideEmpty
    var selectedItemsIds by rememberSaveable { mutableStateOf(emptySet<Long>()) }
    val searchFocusRequester = remember { FocusRequester() }
    var focusedSectionKey by rememberSaveable { mutableStateOf<String?>(null) }
    var focusedContentId by rememberSaveable { mutableStateOf<Long?>(null) }
    var restoreResultFocus by remember { mutableStateOf(focusedContentId != null) }
    var hasRequestedInitialSearchFocus by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(isTvPresentation, isPickMode) {
        if (isTvPresentation && !isPickMode && selectedItemsIds.isEmpty() &&
            !hasRequestedInitialSearchFocus && focusedContentId == null
        ) {
            withFrameNanos { }
            if (searchFocusRequester.requestFocus()) {
                hasRequestedInitialSearchFocus = true
            }
        }
    }
    val hapticFeedback = LocalHapticFeedback.current
    val keyboardController = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current

    val preparedItems = remember(listModels) { prepareSearchItems(listModels) }
    val sections = preparedItems.sections
    var groupByTitle by rememberSaveable { mutableStateOf(true) }
    var selectedTitleGroup by rememberSaveable { mutableStateOf<String?>(null) }
    val canGroup = !isTvPresentation && !isPickMode
    val showGroupedResults = canGroup && groupByTitle && titleGroups.items === listModels &&
        titleGroups.variants.isNotEmpty()
    val visibleSections = remember(sections, showGroupedResults, titleGroups) {
        if (!showGroupedResults) sections else buildList {
            val representatives = titleGroups.variants.values.map { it.first() }
            // Keep favourite/history/local rails and per-source failures accessible alongside the grouped matches.
            addAll(sections.filter { it.titleResId != 0 })
            add(SearchResultsListModel(R.string.search_by_title, UnknownContentSource, null, null, representatives, null))
            sections.filter { it.titleResId == 0 }.forEach { section ->
                val unmatched = section.list.filterNot { item -> item.sourceVariantKey in titleGroups.groupedKeys }
                if (unmatched.isNotEmpty() || section.list.isEmpty()) add(section.copy(list = unmatched))
            }
        }
    }
    val supplementaryItems = if (catalogMatches.isEmpty() && otherCatalogs.isEmpty()) preparedItems.supplementaryItems
        else preparedItems.supplementaryItems.filterNot { it is EmptyState }
    val resultsListState = rememberLazyListState()
    val showsProgress = searchState.isSearching || sections.isNotEmpty() || searchState.totalSources > 0 ||
        searchState.failedSources > 0
    val savedSection = sections.firstOrNull { it.sectionKey == focusedSectionKey }
    val savedItem = savedSection?.list?.firstOrNull { it.id == focusedContentId }
    // While sources are loading, keep waiting for the original result instead of jumping to another source.
    val restoreSection = if (savedItem != null) savedSection else if (!searchState.isSearching) {
        savedSection?.takeIf { it.list.isNotEmpty() } ?: sections.firstOrNull { it.list.isNotEmpty() }
    } else {
        null
    }
    val restoreContentId = savedItem?.id ?: restoreSection?.list?.firstOrNull()?.id
    LaunchedEffect(isTvPresentation, restoreResultFocus, restoreSection?.sectionKey) {
        if (isTvPresentation && restoreResultFocus && restoreSection != null) {
            if (resultsListState.layoutInfo.visibleItemsInfo.none { it.key == restoreSection.sectionKey }) {
                val sectionIndex = sections.indexOf(restoreSection) + if (showsProgress) 1 else 0
                resultsListState.scrollToItem(sectionIndex)
            }
        }
    }
    LaunchedEffect(isTvPresentation, restoreResultFocus, restoreContentId, searchState.isSearching) {
        if (isTvPresentation && restoreResultFocus && restoreContentId == null && !searchState.isSearching) {
            withFrameNanos { }
            if (searchFocusRequester.requestFocus()) restoreResultFocus = false
        }
    }
    val selectedItems = remember(selectedItemsIds, listModels) {
        viewModel.getItems(selectedItemsIds)
    }
    val isAllNonLocal = selectedItems.none { it.isLocal }
    fun submitSearch() {
        val advancedQuery = AdvancedSearchParams(
            query = query.trim(),
            title = advancedTitle.trim(),
            tags = advancedTags.trim(),
            author = advancedAuthor.trim(),
        ).takeIf {
            isAdvancedExpanded && (it.title.isNotBlank() || it.tags.isNotBlank() || it.author.isNotBlank())
        }
        if (query.isBlank() && advancedQuery == null) {
            return
        }
        keyboardController?.hide()
        onSubmitSearch(
            query.trim(),
            if (advancedQuery != null) SearchKind.ADVANCED else viewModel.kind.takeUnless {
                it == SearchKind.ADVANCED
            } ?: SearchKind.SIMPLE,
            selectedSourceTypes,
            selectedContentKinds,
            advancedQuery,
            pinnedOnly,
            hideEmpty,
        )
    }

    val resultsPaneTitle = stringResource(R.string.search_results)
    Scaffold(
        modifier = Modifier.semantics { paneTitle = resultsPaneTitle },
        contentWindowInsets = WindowInsets.navigationBars,
        topBar = {
            if (selectedItemsIds.isEmpty() || isPickMode) {
                SearchResultsTopBar(
                    query = query,
                    onQueryChange = { query = it },
                    onBackClick = onBackClick,
                    onSearchClick = ::submitSearch,
                    onOptionsClick = {
                        keyboardController?.hide()
                        showOptionsSheet = true
                    },
                    selectedSourceTypes = selectedSourceTypes,
                    selectedContentKinds = selectedContentKinds,
                    onContentKindsChange = { kinds ->
                        selectedItemsIds = emptySet()
                        viewModel.applyFilters(filters.copy(contentKinds = kinds))
                    },
                    pinnedOnly = pinnedOnly,
                    hideEmpty = hideEmpty,
                    languagePresetTitle = languagePresets.firstOrNull { it.id == filters.languagePresetId }?.title,
                    isAdvancedExpanded = isAdvancedExpanded,
                    onAdvancedExpandedChange = { isAdvancedExpanded = it },
                    advancedTitle = advancedTitle,
                    onAdvancedTitleChange = { advancedTitle = it },
                    advancedTags = advancedTags,
                    onAdvancedTagsChange = { advancedTags = it },
                    advancedAuthor = advancedAuthor,
                    onAdvancedAuthorChange = { advancedAuthor = it },
                    searchFocusRequester = searchFocusRequester.takeIf {
                        isTvPresentation && selectedItemsIds.isEmpty() && !isPickMode
                    },
                    onMoveFocusToResults = ({ restoreResultFocus = true }).takeIf {
                        sections.any { it.list.isNotEmpty() }
                    },
                )
            } else {
                KototoroSelectionTopBar(
                    selectedCount = selectedItemsIds.size,
                    isAllNonLocal = isAllNonLocal,
                    isSingleSelection = selectedItemsIds.size == 1,
                    supportedActions = buildSet {
                        add(SelectionAction.SHARE)
                        add(SelectionAction.FAVOURITE)
                        if (isAllNonLocal) {
                            add(SelectionAction.SAVE)
                        }
                    },
                    onClearSelection = { selectedItemsIds = emptySet() },
                    onActionClick = { action ->
                        when (action) {
                            SelectionAction.SHARE -> {
                                onShareSelection(selectedItems)
                                selectedItemsIds = emptySet()
                            }

                            SelectionAction.FAVOURITE -> {
                                onFavouriteSelection(selectedItems)
                                selectedItemsIds = emptySet()
                            }

                            SelectionAction.SAVE -> {
                                if (isAllNonLocal) {
                                    onSaveSelection(selectedItems)
                                    selectedItemsIds = emptySet()
                                }
                            }

                            else -> Unit
                        }
                    },
                )
            }
        },
    ) { paddingValues ->
        LazyColumn(
            state = resultsListState,
            modifier = Modifier
                .fillMaxSize()
                .then(if (isTvPresentation) Modifier.focusGroup() else Modifier),
            contentPadding = PaddingValues(
                start = 0.dp,
                top = paddingValues.calculateTopPadding() + 12.dp,
                end = 0.dp,
                bottom = paddingValues.calculateBottomPadding() + 12.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            catalogMatches.forEach { (catalog, items) ->
                item(key = "catalog:${catalog.name}", contentType = "catalog_shelf") {
                    Box(Modifier.padding(horizontal = 16.dp)) {
                        CatalogSearchShelf(catalog, items, onOpenCatalogTitle)
                    }
                }
            }
            otherCatalogs.forEach { (format, titles) ->
                item(key = "discovery/${format.name}") {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                        org.skepsun.kototoro.core.ui.search.DiscoveryHeading(stringResource(format.label) + " · " + if (format == org.skepsun.kototoro.search.discovery.DiscoveryFormat.MOVIES) "Wikipedia" else format.provider)
                        androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(titles.size) { index ->
                                Box(Modifier.width(248.dp)) {
                                    DiscoveryTitleRow(titles[index]) { catalogPreview = titles[index] }
                                }
                            }
                        }
                    }
                }
            }
            if (showsProgress) {
                item(key = "search_progress", contentType = "search_progress") {
                    SearchResultsProgress(searchState, sections, viewModel::retryFailedSources)
                }
            }
            if (canGroup && titleGroups.variants.isNotEmpty()) {
                item(key = "search_group_mode") {
                    Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(groupByTitle, onClick = { groupByTitle = true }, label = {
                            Text(stringResource(R.string.search_by_title))
                        })
                        FilterChip(!groupByTitle, onClick = { groupByTitle = false }, label = {
                            Text(stringResource(R.string.search_by_source))
                        })
                    }
                }
            }
            itemsIndexed(
                items = visibleSections,
                key = { _, section -> section.sectionKey },
                contentType = { _, _ -> "search_section" },
            ) { _, section ->
                SearchResultsSection(
                    section = section,
                    posterStyle = posterStyle,
                    cardUiPrefs = cardUiPrefs,
                    selectedItemsIds = selectedItemsIds,
                    selectionEnabled = selectedItemsIds.isNotEmpty() && !isPickMode,
                    canOpenSourceResults = !filters.hasCinemaTypeRestriction ||
                        !SearchContentKind.VIDEO.matches(section.source),
                    isSearching = searchState.isSearching,
                    isRetrying = section.sectionKey in searchState.retryingSectionKeys,
                    sourceVariants = if (section.titleResId == R.string.search_by_title) titleGroups.variants else emptyMap(),
                    onRetryClick = { viewModel.retrySource(section) },
                    onSectionClick = {
                        if (section.titleResId == R.string.favourites) {
                            viewModel.showFavouriteCategories(section.list.map { it.id })
                        } else {
                            onOpenSourceResults(section)
                        }
                    },
                    onItemClick = { item ->
                        if (selectedItemsIds.isNotEmpty() && !isPickMode) {
                            hapticFeedback.performSelectionHapticFeedback()
                            selectedItemsIds = selectedItemsIds.toggle(item.id)
                        } else if (isPickMode) {
                            onPickContent(item.toContentWithOverride())
                        } else if (section.titleResId == R.string.search_by_title) {
                            selectedTitleGroup = item.sourceVariantKey
                        } else {
                            val content = item.toContentWithOverride()
                            onOpenContent(
                                content,
                                contentListSharedElementKey(item, null),
                            )
                        }
                    },
                    onItemLongClick = { item ->
                        if (!isPickMode) {
                            selectedItemsIds = selectedItemsIds.toggle(item.id)
                        }
                    },
                    restoreFocusToId = restoreContentId.takeIf {
                        isTvPresentation && restoreResultFocus && restoreSection?.sectionKey == section.sectionKey
                    },
                    onItemFocused = { item ->
                        focusedSectionKey = section.sectionKey
                        focusedContentId = item.id
                        restoreResultFocus = false
                    },
                    onMoveVerticalFocus = { delta ->
                        val sectionIndex = sections.indexOf(section)
                        val candidates = if (delta > 0) {
                            sections.drop(sectionIndex + 1)
                        } else {
                            sections.take(sectionIndex).asReversed()
                        }
                        val targetSection = candidates.firstOrNull { it.list.isNotEmpty() }
                        if (targetSection == null) {
                            false
                        } else {
                            val itemIndex = section.list.distinctBy { it.id }
                                .indexOfFirst { it.id == focusedContentId }.coerceAtLeast(0)
                            val targetItems = targetSection.list.distinctBy { it.id }
                            focusedSectionKey = targetSection.sectionKey
                            focusedContentId = targetItems[itemIndex.coerceAtMost(targetItems.lastIndex)].id
                            restoreResultFocus = true
                            true
                        }
                    },
                )
            }

            items(
                items = supplementaryItems,
                key = { item -> "extra_${item.javaClass.simpleName}_${item.hashCode()}" },
                contentType = { "search_supplementary" },
            ) { item ->
                SearchSupplementaryItem(
                    item = item,
                    onContinueSearch = viewModel::continueSearch,
                    onAdjustFilters = { showOptionsSheet = true },
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        }
    }

    selectedTitleGroup?.let(titleGroups.variants::get)?.let { variants ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { selectedTitleGroup = null },
            title = { Text(variants.first().title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = {
                LazyColumn(Modifier.heightIn(max = 350.dp)) {
                    items(variants, key = { it.sourceVariantKey }) { item ->
                        val sourceTitle = item.source.getTitle(context)
                        val sourceSummary = item.source.getSummary(context)
                        TvTextButton(modifier = Modifier.fillMaxWidth(), onClick = {
                            selectedTitleGroup = null
                            onOpenContent(item.toContentWithOverride(), null)
                        }) {
                            Column(Modifier.fillMaxWidth()) {
                                Text(sourceTitle)
                                if (!sourceSummary.isNullOrBlank()) Text(sourceSummary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TvTextButton(onClick = { selectedTitleGroup = null }) { Text(stringResource(R.string.close)) }
            },
        )
    }

    if (showOptionsSheet) {
        SearchFilterSheet(
            sourceTypes = selectedSourceTypes,
            contentKinds = selectedContentKinds,
            pinnedOnly = pinnedOnly,
            hideEmpty = hideEmpty,
            languagePresets = languagePresets,
            activeLanguagePresetId = filters.languagePresetId,
            blacklistedTagCount = globalTagBlacklist.size,
            onApply = viewModel::applyFilters,
            onManageLanguagePresets = onManageLanguagePresets,
            onOpenGlobalTagBlacklist = onOpenGlobalTagBlacklist,
            onDismissRequest = { showOptionsSheet = false },
        )
    }
}

@Composable
private fun SearchResultsProgress(
    state: SearchResultsState,
    sections: List<SearchResultsListModel>,
    onRetryFailed: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = if (state.isRefreshing) stringResource(R.string.search_refreshing_results) else
                    stringResource(R.string.search_loaded_results, sections.sumOf { it.list.distinctBy { it.id }.size }),
                style = MaterialTheme.typography.titleSmall,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (state.totalSources > 0) {
                    Text(
                        text = stringResource(R.string.search_sources_progress, state.completedSources, state.totalSources),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (state.failedSources > 0) {
                    Text(
                        text = stringResource(R.string.search_sources_failed, state.failedSources),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
            if (state.isSearching) {
                if (state.totalSources > 0) {
                    LinearProgressIndicator(
                        progress = { state.completedSources.toFloat() / state.totalSources },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            } else if (state.failedSources > 0) {
                TvTextButton(onClick = onRetryFailed, modifier = Modifier.align(Alignment.End)) {
                    Text(stringResource(R.string.search_retry_failed_sources))
                }
            }
        }
    }
}

@Composable
private fun SearchResultsTopBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onBackClick: () -> Unit,
    onSearchClick: () -> Unit,
    onOptionsClick: () -> Unit,
    selectedSourceTypes: Set<SourceType>,
    selectedContentKinds: Set<SearchContentKind>,
    onContentKindsChange: (Set<SearchContentKind>) -> Unit,
    pinnedOnly: Boolean,
    hideEmpty: Boolean,
    languagePresetTitle: String?,
    isAdvancedExpanded: Boolean,
    onAdvancedExpandedChange: (Boolean) -> Unit,
    advancedTitle: String,
    onAdvancedTitleChange: (String) -> Unit,
    advancedTags: String,
    onAdvancedTagsChange: (String) -> Unit,
    advancedAuthor: String,
    onAdvancedAuthorChange: (String) -> Unit,
    searchFocusRequester: FocusRequester? = null,
    onMoveFocusToResults: (() -> Unit)? = null,
) {
    val isTvPresentation = LocalUiPresentationConfig.current.isTv
    // Keep the whole input row above the space switcher's dock handle (it sits 72dp below the status
    // bar at the screen edge): a taller header put the search button underneath it.
    Surface {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(vertical = 8.dp)
                .then(if (isTvPresentation) Modifier.focusGroup() else Modifier)
                .onKeyEvent { event ->
                    if (isTvPresentation && !isAdvancedExpanded &&
                        event.key == Key.DirectionDown && onMoveFocusToResults != null
                    ) {
                        if (event.type == KeyEventType.KeyDown) onMoveFocusToResults()
                        true
                    } else {
                        false
                    }
                },
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                IconButton(
                    onClick = onBackClick,
                    modifier = Modifier.tvFocusable(shape = CircleShape, addFocusTarget = false),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.back),
                    )
                }
                OutlinedTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    modifier = Modifier
                        .weight(1f)
                        .then(searchFocusRequester?.let { Modifier.focusRequester(it) } ?: Modifier)
                        .tvTextInputFocusEscape(horizontalWhenIdle = true),
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.search_content)) },
                    shape = RoundedCornerShape(18.dp),
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = null,
                        )
                    },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(
                                onClick = { onQueryChange("") },
                                modifier = Modifier.tvFocusable(shape = CircleShape, addFocusTarget = false),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Clear,
                                    contentDescription = stringResource(R.string.clear),
                                )
                            }
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSearchClick() }),
                )
                FilledIconButton(
                    onClick = onSearchClick,
                    enabled = query.isNotBlank() || (isAdvancedExpanded &&
                        (advancedTitle.isNotBlank() || advancedTags.isNotBlank() || advancedAuthor.isNotBlank())),
                    modifier = Modifier
                        .size(48.dp)
                        .tvFocusable(shape = CircleShape, addFocusTarget = false),
                ) {
                    Icon(Icons.Filled.Search, contentDescription = stringResource(R.string.search))
                }
            }

            SearchMediaChips(
                selected = selectedContentKinds,
                onSelect = onContentKindsChange,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            )
            SearchToolsRow(
                advancedExpanded = isAdvancedExpanded,
                onAdvancedClick = { onAdvancedExpandedChange(!isAdvancedExpanded) },
                hasActiveFilters = selectedSourceTypes.size < ALL_SOURCE_TYPES.size ||
                    selectedContentKinds.size < ALL_SEARCH_CONTENT_KINDS.size || pinnedOnly || hideEmpty ||
                    languagePresetTitle != null,
                onFiltersClick = onOptionsClick,
                filterSummary = searchFilterSummaryLabels(
                    sourceTypes = selectedSourceTypes,
                    contentKinds = selectedContentKinds,
                    pinnedOnly = pinnedOnly,
                    hideEmpty = hideEmpty,
                    languagePresetTitle = languagePresetTitle,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            )

            if (isAdvancedExpanded) {
                SearchAdvancedFields(
                    title = advancedTitle,
                    onTitleChange = onAdvancedTitleChange,
                    tags = advancedTags,
                    onTagsChange = onAdvancedTagsChange,
                    author = advancedAuthor,
                    onAuthorChange = onAdvancedAuthorChange,
                    onSearch = onSearchClick,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
        }
    }
}

/** What the active filters narrow the search to, for the tools row; empty when nothing is narrowed. */
@Composable
private fun searchFilterSummaryLabels(
    sourceTypes: Set<SourceType>,
    contentKinds: Set<SearchContentKind>,
    pinnedOnly: Boolean,
    hideEmpty: Boolean,
    languagePresetTitle: String?,
): List<String> = buildList {
    if (contentKinds.size < ALL_SEARCH_CONTENT_KINDS.size) {
        add(SEARCH_CONTENT_KIND_OPTIONS.filter { it.kind in contentKinds }
            .map { stringResource(it.titleRes) }.joinToString(" · "))
    }
    if (sourceTypes.size < ALL_SOURCE_TYPES.size) {
        val single = SOURCE_TYPE_OPTIONS.singleOrNull { it.type in sourceTypes }
        add(if (single != null) stringResource(single.titleRes) else
            stringResource(R.string.search_source_type_count, sourceTypes.size))
    }
    languagePresetTitle?.let { add(it) }
    if (pinnedOnly) add(stringResource(R.string.pinned_sources_only))
    if (hideEmpty) add(stringResource(R.string.hide_empty_sources))
}

@Composable
private fun SearchResultsSection(
    section: SearchResultsListModel,
    posterStyle: CompactPosterCardStyle,
    cardUiPrefs: org.skepsun.kototoro.list.ui.compose.ContentCardUiPrefs,
    selectedItemsIds: Set<Long>,
    selectionEnabled: Boolean,
    canOpenSourceResults: Boolean,
    isSearching: Boolean,
    isRetrying: Boolean,
    sourceVariants: Map<String, List<ContentListModel>> = emptyMap(),
    onRetryClick: () -> Unit,
    onSectionClick: () -> Unit,
    onItemClick: (ContentListModel) -> Unit,
    onItemLongClick: (ContentListModel) -> Unit,
    restoreFocusToId: Long?,
    onItemFocused: (ContentListModel) -> Unit,
    onMoveVerticalFocus: (Int) -> Boolean,
) {
    val context = LocalContext.current
    val isTvPresentation = LocalUiPresentationConfig.current.isTv
    val rowState = rememberLazyListState()
    val scrollIntensity = rememberHorizontalRailScrollIntensity(rowState)
    val uniqueItems = remember(section.list) { section.list.distinctBy { it.sourceVariantKey } }
    val resultFocusRequester = remember { FocusRequester() }
    LaunchedEffect(restoreFocusToId, uniqueItems) {
        val targetId = restoreFocusToId ?: return@LaunchedEffect
        val targetIndex = uniqueItems.indexOfFirst { it.id == targetId }
        if (targetIndex < 0) return@LaunchedEffect
        val targetKey = "${section.sectionKey}_${uniqueItems[targetIndex].sourceVariantKey}"
        if (rowState.layoutInfo.visibleItemsInfo.none { it.key == targetKey }) {
            rowState.scrollToItem(targetIndex)
        }
        snapshotFlow { rowState.layoutInfo.visibleItemsInfo.any { it.key == targetKey } }.first { it }
        withFrameNanos { }
        resultFocusRequester.requestFocus()
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (LocalUiPresentationConfig.current.isTv) Modifier.focusGroup() else Modifier),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (isTvPresentation) 24.dp else 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = section.getTitle(context),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (uniqueItems.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.search_displayed_results, uniqueItems.size),
                    style = if (isTvPresentation) {
                        MaterialTheme.typography.bodyLarge
                    } else {
                        MaterialTheme.typography.labelSmall
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
            if (section.titleResId == R.string.favourites) {
                IconButton(onClick = onSectionClick, modifier = Modifier.tvIconButtonRing()) {
                    Icon(
                        painterResource(R.drawable.ic_arrow_forward),
                        contentDescription = stringResource(R.string.favourites),
                    )
                }
            } else if (section.source !== UnknownContentSource && canOpenSourceResults) {
                Button(
                    onClick = onSectionClick,
                    modifier = Modifier.tvFocusable(shape = RoundedCornerShape(12.dp), addFocusTarget = false),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                ) {
                    Text(
                        text = stringResource(R.string.show_all),
                        style = if (isTvPresentation) {
                            MaterialTheme.typography.bodyLarge
                        } else {
                            MaterialTheme.typography.labelLarge
                        },
                    )
                }
            }
        }

        if (section.list.isNotEmpty()) {
            val railAnimationFactor = rememberRailAnimationFactor()
            LazyRow(
                state = rowState,
                contentPadding = PaddingValues(horizontal = if (isTvPresentation) 24.dp else 12.dp),
                horizontalArrangement = Arrangement.spacedBy(if (isTvPresentation) 16.dp else 6.dp),
                modifier = Modifier
                    .then(if (isTvPresentation) Modifier.focusGroup() else Modifier)
                    .onKeyEvent { event ->
                        val delta = when (event.key) {
                            Key.DirectionDown -> 1
                            Key.DirectionUp -> -1
                            else -> 0
                        }
                        isTvPresentation && delta != 0 &&
                            (event.type != KeyEventType.KeyDown || onMoveVerticalFocus(delta))
                    },
            ) {
                itemsIndexed(
                    items = uniqueItems,
                    key = { _, item ->
                        "${section.sectionKey}_${item.sourceVariantKey}"
                    },
                    contentType = { _, _ -> "search_result_card" },
                ) { index, item ->
                    HorizontalRailAnimatedVisibility(
                        animationKey = "search_${section.sectionKey}_${item.sourceVariantKey}",
                        index = index,
                        listState = rowState,
                        scrollIntensity = scrollIntensity,
                        animationFactor = railAnimationFactor,
                        enableScrollLinkedAnimation = false,
                    ) { animatedModifier ->
                        Column(
                            modifier = animatedModifier.width(posterStyle.itemWidth),
                        ) {
                            KototoroContentCard(
                                model = item,
                                isSelected = item.id in selectedItemsIds,
                                selectionModeActive = selectionEnabled,
                                sharedTransitionEnabled = true,
                                cardStyle = posterStyle,
                                uiPrefs = cardUiPrefs,
                                onClick = { onItemClick(item) },
                                onLongClick = { onItemLongClick(item) },
                                focusRequester = resultFocusRequester.takeIf { item.id == restoreFocusToId },
                                onFocused = { onItemFocused(item) },
                            )
                            sourceVariants[item.sourceVariantKey]?.size?.let { count ->
                                TvTextButton(modifier = Modifier.fillMaxWidth(), onClick = { onItemClick(item) }) {
                                    Text(pluralStringResource(R.plurals.search_source_variants, count, count),
                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            val cinema = remember(item.source.name, item.manga.sourceData) { item.manga.cinemaKind() }
                            if (cinema != null) {
                                Text(
                                    text = stringResource(
                                        if (cinema == CinemaKind.MOVIE) R.string.cinema_movie else R.string.cinema_series_title,
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                }
            }
        } else if (section.error == null) {
            Text(
                text = stringResource(R.string.nothing_found),
                modifier = Modifier.padding(horizontal = 16.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        section.error?.let { error ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = error.getDisplayMessage(context.resources),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                if (isRetrying) {
                    CircularProgressIndicator(modifier = Modifier.padding(12.dp).size(24.dp))
                } else {
                    TvTextButton(onClick = onRetryClick, enabled = !isSearching) {
                        Text(stringResource(R.string.retry))
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchSupplementaryItem(
    item: ListModel,
    onContinueSearch: () -> Unit,
    onAdjustFilters: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (item) {
        is ButtonFooter -> {
            Button(
                onClick = onContinueSearch,
                modifier = modifier
                    .fillMaxWidth()
                    .tvFocusable(shape = RoundedCornerShape(12.dp), addFocusTarget = false),
            ) {
                Text(stringResource(item.textResId))
            }
        }

        is EmptyState -> {
            Surface(
                modifier = modifier.fillMaxWidth(),
                tonalElevation = 1.dp,
                shape = MaterialTheme.shapes.large,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        painter = painterResource(item.icon),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(36.dp),
                    )
                    Text(
                        text = stringResource(item.textPrimary),
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = stringResource(item.textSecondary),
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (item.actionStringRes != 0) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Button(
                            onClick = onContinueSearch,
                            modifier = Modifier.tvFocusable(shape = RoundedCornerShape(12.dp), addFocusTarget = false),
                        ) {
                            Text(stringResource(item.actionStringRes))
                        }
                    }
                    TvTextButton(onClick = onAdjustFilters) {
                        Text(stringResource(R.string.filter))
                    }
                }
            }
        }

        is LoadingFooter,
        LoadingState -> {
            Box(
                modifier = modifier
                    .fillMaxWidth()
                    .padding(vertical = 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        }

        else -> Unit
    }
}

private fun <T> Set<T>.toggle(item: T): Set<T> {
    return if (item in this) this - item else this + item
}
