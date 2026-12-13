package org.skepsun.kototoro.search.ui.compose

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.skepsun.kototoro.R
import org.skepsun.kototoro.core.nav.AppRouter
import org.skepsun.kototoro.core.parser.starter.StarterSource
import org.skepsun.kototoro.core.ui.search.DiscoveryArtCard
import org.skepsun.kototoro.core.ui.search.DiscoveryHeading
import org.skepsun.kototoro.home.data.PopularCatalog
import org.skepsun.kototoro.home.ui.openPopularCatalog
import org.skepsun.kototoro.main.ui.navigation3.LocalMainTabActive
import org.skepsun.kototoro.parsers.util.runCatchingCancellable
import org.skepsun.kototoro.search.discovery.*
import org.skepsun.kototoro.search.domain.*

internal val genreLabels = mapOf(
    "fantasy" to R.string.discovery_fantasy, "mystery" to R.string.discovery_mystery,
    "scifi" to R.string.discovery_scifi, "adventure" to R.string.discovery_adventure,
    "drama" to R.string.discovery_drama, "romance" to R.string.discovery_romance,
    "comedy" to R.string.discovery_comedy, "history" to R.string.discovery_history,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SearchHomeRoute(
    contentPadding: PaddingValues, onSearch: (SearchNavigationRequest) -> Unit, router: AppRouter,
    initialFormat: DiscoveryFormat? = null, focusOnOpen: Boolean = false,
    viewModel: SearchHomeViewModel = hiltViewModel(),
) {
    var format by rememberSaveable(initialFormat) { mutableStateOf(initialFormat) }
    var fanfiction by rememberSaveable { mutableStateOf(false) }
    if (fanfiction) FanfictionDialog(viewModel, router) { fanfiction = false }
    var genre by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var preview by remember { mutableStateOf<DiscoveryTitle?>(null) }
    val listState = rememberLazyListState()
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = remember { FocusRequester() }
    val active = LocalMainTabActive.current
    val recent by viewModel.recent.collectAsStateWithLifecycle()
    val saved by viewModel.savedSearches.searches.collectAsStateWithLifecycle()
    var alphabetical by rememberSaveable { mutableStateOf(false) }
    val russian = isDiscoveryRussian()
    val chosen = format
    val needle = query.trim()
    val context = androidx.compose.ui.platform.LocalContext.current
    val journal = remember(context) { org.skepsun.kototoro.favourites.ui.compose.LibraryJournal(context) }
    var revision by remember { mutableIntStateOf(0) }
    LaunchedEffect(journal) { journal.changes().collect { revision++ } }
    val scopePicks = remember(chosen, genre, revision) {
        discoveryPicks.filter { !journal.hidden(it.libraryContent().id) && (chosen == null || it.format == chosen) && (genre == null || genre in it.genres) }
    }
    val matching = remember(scopePicks, needle) { scopePicks.filter { it.matches(needle) } }
    var retry by remember(chosen) { mutableIntStateOf(0) }
    var availableOnly by rememberSaveable(chosen) { mutableStateOf(true) }
    val liveFormat = chosen?.takeIf { active && !availableOnly && genre == null && needle.isEmpty() }
    val remote by key(liveFormat, retry) {
        produceState<Result<List<DiscoveryTitle>>?>(null) {
            if (liveFormat != null) value = runCatchingCancellable { viewModel.browse(liveFormat, refresh = retry != 0) }
        }
    }
    val visibleTitles = remember(remote, matching) { (remote?.getOrNull().orEmpty() + matching).distinct() }
    val badges by remember(visibleTitles) { viewModel.shelves(visibleTitles) }.collectAsStateWithLifecycle(emptyMap())
    LaunchedEffect(chosen, genre) { listState.scrollToItem(0) }
    LaunchedEffect(focusOnOpen, active) {
        if (focusOnOpen && active) {
            withFrameNanos { }
            focus.requestFocus()
            keyboard?.show()
        }
    }
    fun back() {
        when {
            query.isNotEmpty() -> query = ""
            genre != null -> genre = null
            else -> format = null
        }
    }
    BackHandler(enabled = active && preview == null && (query.isNotEmpty() || genre != null || chosen != null)) { back() }
    fun submit(text: String, type: DiscoveryFormat?, catalogFirst: Boolean = true) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        preview = null
        keyboard?.hide()
        viewModel.record(trimmed)
        onSearch(SearchNavigationRequest(trimmed, SearchKind.SIMPLE, ALL_SOURCE_TYPES,
            type?.let { setOf(it.scope) } ?: ALL_SEARCH_CONTENT_KINDS, null, false, true, requestId = System.nanoTime(), catalogFirst = catalogFirst))
    }
    fun shuffle() {
        val candidates = scopePicks.filter { it != preview }
        preview = candidates.randomOrNull() ?: scopePicks.firstOrNull()
    }
    preview?.let { selected ->
        DiscoveryTitleSheet(selected, router, { preview = null }, { text, type -> submit(text, type, catalogFirst = false) },
            onShuffle = if (selected in scopePicks && scopePicks.size > 1) ::shuffle else null)
    }
    val palette = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxSize(), color = palette.surface, contentColor = palette.onSurface) {
        BoxWithConstraints(Modifier.fillMaxSize().padding(contentPadding), contentAlignment = Alignment.TopCenter) {
            val columns = if (maxWidth >= 600.dp) 3 else 2
            Column(Modifier.widthIn(max = 820.dp).fillMaxSize().padding(horizontal = 16.dp)) {
                TextField(value = query, onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 6.dp)
                        .focusProperties { canFocus = active }.focusRequester(focus).testTag("global-search-query"),
                    shape = RoundedCornerShape(24.dp), singleLine = true,
                    placeholder = { Text(stringResource(R.string.discovery_hint), maxLines = 1) },
                    leadingIcon = { Icon(Icons.Default.Search, null) },
                    trailingIcon = if (query.isEmpty()) null else ({
                        IconButton(onClick = { query = "" }) { Icon(Icons.Default.Close, stringResource(R.string.clear)) }
                    }),
                    colors = TextFieldDefaults.colors(
                        focusedTextColor = palette.onSurface, unfocusedTextColor = palette.onSurface,
                        focusedContainerColor = palette.surfaceContainerHigh, unfocusedContainerColor = palette.surfaceContainerHigh,
                        focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                        unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { submit(query, chosen) }),
                )
                LazyColumn(state = listState, modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (chosen != null || genre != null) item {
                        TextButton(onClick = { if (genre != null) genre = null else format = null }) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(listOfNotNull(chosen?.let { stringResource(it.label) }, genre?.let { stringResource(genreLabels.getValue(it)) })
                                .joinToString("  /  "))
                        }
                    }
                    if (needle.isNotEmpty() || genre != null) item {
                        androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            item { FilterChip(chosen == null, { format = null }, { Text(stringResource(R.string.discovery_all)) }) }
                            items(DiscoveryFormat.entries) { entry ->
                                FilterChip(chosen == entry, { format = entry }, { Text(stringResource(entry.label)) })
                            }
                        }
                    }
                    if (needle.isNotEmpty()) {
                        item {
                            Button(onClick = { submit(needle, chosen) }, modifier = Modifier.fillMaxWidth().testTag("global-search-submit")) {
                                Text(stringResource(R.string.discovery_submit, needle), maxLines = 2)
                            }
                            val bookmark = SavedDiscoverySearch(needle, chosen)
                            TextButton(onClick = { viewModel.savedSearches.toggle(bookmark) }) {
                                Text(stringResource(if (bookmark in saved) R.string.discovery_unpin else R.string.discovery_pin))
                            }
                        }
                    } else if (chosen == null && genre == null) {
                        item { DiscoveryHeading(stringResource(R.string.discovery_formats)) }
                        items(DiscoveryFormat.entries.chunked(columns)) { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                                row.forEach { entry ->
                                    DiscoveryArtCard(stringResource(entry.label), { format = entry }, Modifier.weight(1f).height(96.dp)) {
                                        coil3.compose.AsyncImage(entry.art, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
                                    }
                                }
                            }
                        }
                    }
                    if (needle.isEmpty()) {
                        item {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween) {
                                DiscoveryHeading(stringResource(R.string.discovery_genres))
                                TextButton(onClick = ::shuffle) { Text(stringResource(R.string.discovery_surprise)) }
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                genreLabels.forEach { (id, label) ->
                                    if (discoveryPicks.any { (chosen == null || chosen == it.format) && id in it.genres }) {
                                        FilterChip(genre == id, { genre = id.takeUnless { it == genre } }, { Text(stringResource(label)) })
                                    }
                                }
                            }
                        }
                    }
                    if (saved.isNotEmpty() && chosen == null && genre == null && needle.isEmpty()) {
                        item { DiscoveryHeading(stringResource(R.string.discovery_saved)) }
                        items(saved, key = { "saved/" + it.key }) { search ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(onClick = { submit(search.query, search.format) }, modifier = Modifier.weight(1f)) {
                                    Text(listOfNotNull(search.query, search.format?.let { stringResource(it.label) }).joinToString(" · "))
                                }
                                IconButton(onClick = { viewModel.savedSearches.toggle(search) }) {
                                    Icon(Icons.Default.Close, stringResource(R.string.discovery_unpin))
                                }
                            }
                        }
                    }
                    val recents = recent.filter { it.contains(needle, ignoreCase = true) }.take(4)
                    if (chosen == null && genre == null && recents.isNotEmpty()) {
                        item { DiscoveryHeading(stringResource(R.string.recent_queries)) }
                        items(recents, key = { "history/$it" }) { text ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(onClick = { submit(text, null) }, modifier = Modifier.weight(1f)) { Text(text, maxLines = 2) }
                                IconButton(onClick = { viewModel.forget(text) }) {
                                    Icon(Icons.Default.Close, stringResource(R.string.discovery_remove_query))
                                }
                            }
                        }
                    }
                    if (chosen != null && genre == null && needle.isEmpty()) {
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(availableOnly, { availableOnly = true }, { Text(stringResource(R.string.available_editions)) })
                                FilterChip(!availableOnly, { availableOnly = false }, { Text(stringResource(R.string.catalog_all_titles)) })
                            }
                        }
                        if (availableOnly) {
                            item { AvailableEditions(chosen, router, viewModel) }
                            if (chosen == DiscoveryFormat.BOOKS) item {
                                OutlinedButton(onClick = { fanfiction = true }) { Text(stringResource(R.string.fanfiction)) }
                            }
                        } else {
                            item {
                                val starter = when (chosen) {
                                    DiscoveryFormat.BOOKS -> StarterSource.AMURATSU_STARTER_BOOKS
                                    DiscoveryFormat.MOVIES -> StarterSource.AMURATSU_STARTER_MOVIES
                                    DiscoveryFormat.SERIES -> StarterSource.AMURATSU_STARTER_SERIES
                                    else -> null
                                }
                                if (chosen == DiscoveryFormat.BOOKS) OutlinedButton(onClick = { fanfiction = true }) { Text(stringResource(R.string.fanfiction)) }
                                if (starter != null) OutlinedButton(onClick = { router.openList(starter, null, null) }) {
                                    Text(stringResource(R.string.discovery_offline))
                                } else if (chosen == DiscoveryFormat.ANIME || chosen == DiscoveryFormat.MANGA) {
                                    OutlinedButton(onClick = { router.openPopularCatalog(if (chosen == DiscoveryFormat.ANIME) PopularCatalog.ANIME else PopularCatalog.MANGA) }) {
                                        Text(stringResource(R.string.discovery_catalog))
                                    }
                                }
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    DiscoveryHeading(chosen.provider)
                                    FilterChip(alphabetical, { alphabetical = !alphabetical }, { Text(stringResource(R.string.discovery_az)) })
                                }
                            }
                            val result = remote
                            when {
                                result == null -> item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                                result.isFailure -> item {
                                    Text(stringResource(R.string.discovery_unavailable), color = palette.onSurfaceVariant)
                                    TextButton(onClick = { retry++ }) { Text(stringResource(R.string.retry)) }
                                }
                                result.getOrThrow().isEmpty() -> item { Text(stringResource(R.string.discovery_no_matches)) }
                                else -> items(if (alphabetical) result.getOrThrow().sortedBy { it.title(russian).lowercase() } else result.getOrThrow()) { title -> DiscoveryTitleRow(title, badges[title].orEmpty(), { router.showFavoriteDialog(title.libraryContent()) }) { preview = title } }
                            }
                        }
                    }
                    if ((chosen != null && !availableOnly || genre != null || needle.isNotEmpty()) && matching.isNotEmpty()) {
                        item { DiscoveryHeading(stringResource(if (needle.isEmpty()) R.string.discovery_picks else R.string.discovery_ideas)) }
                        items(matching) { item -> DiscoveryTitleRow(item, badges[item].orEmpty(), { router.showFavoriteDialog(item.libraryContent()) }) { preview = item } }
                    }
                }
            }
        }
    }
}
