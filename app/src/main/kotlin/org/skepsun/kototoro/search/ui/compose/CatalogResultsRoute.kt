package org.skepsun.kototoro.search.ui.compose

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import org.skepsun.kototoro.R
import org.skepsun.kototoro.core.nav.AppRouter
import org.skepsun.kototoro.parsers.util.runCatchingCancellable
import org.skepsun.kototoro.search.discovery.*
import org.skepsun.kototoro.search.domain.*

@Composable
internal fun CatalogResultsRoute(
    query: String,
    formats: List<String>,
    router: AppRouter,
    onBack: () -> Unit,
    onSearch: (SearchNavigationRequest) -> Unit,
    viewModel: SearchHomeViewModel = hiltViewModel(),
) {
    val initialFormat = DiscoveryFormat.entries.singleOrNull { it.scope.name in formats }
    var selected by rememberSaveable(query, initialFormat) { mutableStateOf(initialFormat) }
    var input by rememberSaveable(query) { mutableStateOf(query) }
    var preview by remember(query) { mutableStateOf<DiscoveryTitle?>(null) }
    var attempt by remember(query) { mutableIntStateOf(0) }
    var people by rememberSaveable(query) { mutableStateOf(false) }
    if (people) PeopleSearchDialog(query, viewModel, router) { people = false }
    val pages = remember(query, attempt) { mutableStateMapOf<DiscoveryFormat, Result<List<DiscoveryTitle>>>() }
    val requested = remember(selected) { selected?.let(::listOf) ?: DiscoveryFormat.entries.toList() }
    LaunchedEffect(query, requested, attempt) {
        requested.filterNot(pages::containsKey).forEach { format ->
            launch { pages[format] = runCatchingCancellable { viewModel.search(format, query) } }
        }
    }
    val key = remember(query) { query.discoveryKey() }
    val rows by remember(pages, requested, key) {
        derivedStateOf {
            val remote = requested.flatMap { pages[it]?.getOrNull().orEmpty() }
            val offline = discoveryPicks.filter { it.format in requested && it.searchRank(key) < 5 }
            val names = remote.mapTo(hashSetOf()) { it.format to it.name.discoveryKey() }
            (remote + offline.filterNot { it.format to it.name.discoveryKey() in names })
                .distinctBy { it.format to (it.url ?: it.name) }.sortedBy { it.searchRank(key) }
        }
    }
    val russian = isDiscoveryRussian()
    val settled = requested.all(pages::containsKey)
    val correction by produceState<String?>(null, query, requested, settled, russian) {
        value = null
        if (settled && requested.any { pages[it]?.isSuccess == true } && rows.none { it.searchRank(key) <= 1 }) {
            value = viewModel.spelling(query, requested, russian)
        }
    }
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("amuratsu_discovery", android.content.Context.MODE_PRIVATE) }
    var speed by remember { mutableStateOf(prefs.getInt("wordsPerMinute", 0).takeIf { it > 0 }) }
    var limits by remember(query) { mutableStateOf(CatalogLimits()) }
    var refining by remember { mutableStateOf(false) }
    val filtered = remember(rows, speed, limits) { rows.filter { limits.accepts(it, speed) } }
    val editions = remember(filtered) { filtered.groupBy(DiscoveryTitle::editionGroup) }
    if (refining) CatalogRefinements(rows, limits, speed, { new, readingSpeed ->
        limits = new
        speed = readingSpeed
        prefs.edit().putInt("wordsPerMinute", readingSpeed ?: 0).apply()
    }) { refining = false }
    val shelves by remember(rows) { viewModel.shelves(rows) }.collectAsStateWithLifecycle(emptyMap())
    val keyboard = LocalSoftwareKeyboardController.current
    fun submit(text: String, format: DiscoveryFormat?, catalog: Boolean) {
        val term = text.trim()
        if (term.isEmpty()) return
        keyboard?.hide()
        viewModel.record(term)
        onSearch(SearchNavigationRequest(term, SearchKind.SIMPLE, ALL_SOURCE_TYPES,
            format?.let { setOf(it.scope) } ?: ALL_SEARCH_CONTENT_KINDS, null, false, true,
            requestId = System.nanoTime(), catalogFirst = catalog))
    }
    preview?.let { item ->
        DiscoveryTitleSheet(item, router, { preview = null }, { text, format ->
            preview = null
            submit(text, format, false)
        }, bookEditions = editions[item.editionGroup()].orEmpty(), onEditionSelected = { preview = it })
    }
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(horizontal = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back)) }
                OutlinedTextField(value = input, onValueChange = { input = it }, singleLine = true,
                    modifier = Modifier.weight(1f), shape = MaterialTheme.shapes.extraLarge,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { submit(input, selected, true) }),
                    trailingIcon = { IconButton(onClick = { submit(input, selected, true) }, enabled = input.isNotBlank()) {
                        Icon(Icons.Default.Search, stringResource(R.string.search))
                    } })
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item { FilterChip(selected == null, { selected = null }, { Text(stringResource(R.string.discovery_all)) }) }
                items(DiscoveryFormat.entries.toList()) { format ->
                    FilterChip(selected == format, { selected = format }, { Text(stringResource(format.label)) })
                }
            }
            val loading = requested.any { it !in pages }
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth().height(3.dp))
            else Spacer(Modifier.height(3.dp))
            key(query, selected) {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                    // This first key never moves as providers arrive. A user at the top stays at the top.
                    item(key = "catalog-heading") {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.search_results), style = MaterialTheme.typography.titleMedium)
                            var menu by remember { mutableStateOf(false) }
                            Box {
                                IconButton({ menu = true }) {
                                    Icon(androidx.compose.ui.res.painterResource(R.drawable.ic_more_vert), stringResource(R.string.more_options))
                                }
                                DropdownMenu(menu, { menu = false }) {
                                    DropdownMenuItem({ Text(stringResource(R.string.discovery_source_search)) },
                                        { menu = false; submit(query, selected, false) })
                                    if (limits != CatalogLimits() || rows.any { it.minutes != null || it.words != null || it.textLanguages.isNotEmpty() ||
                                            it.audioLanguages.isNotEmpty() || it.subtitleLanguages.isNotEmpty() }) {
                                        DropdownMenuItem({ Text(stringResource(R.string.catalog_limits)) }, { menu = false; refining = true })
                                    }
                                    DropdownMenuItem({ Text(stringResource(R.string.discovery_people)) }, { menu = false; people = true })
                                }
                            }
                        }
                    }
                    correction?.let { suggestion -> item(key = "spelling") {
                        TextButton({ submit(suggestion, selected, true) }) { Text(stringResource(R.string.catalog_try_spelling, suggestion)) }
                    } }
                    items(editions.values.toList(), key = { it.first().editionGroup() }) { group ->
                        val item = group.firstOrNull { shelves[it].orEmpty().isNotEmpty() } ?: group.firstOrNull { !it.isAudiobook } ?: group.first()
                        DiscoveryTitleRow(item, shelves[item].orEmpty(), { router.showFavoriteDialog(item.libraryContent()) }) { preview = item }
                    }
                    if (!loading && filtered.isEmpty()) item { Text(stringResource(R.string.discovery_no_matches)) }
                    if (!loading && requested.any { pages[it]?.isFailure == true }) item {
                        TextButton(onClick = { attempt++ }) { Text(stringResource(R.string.retry)) }
                    }
                }
            }
        }
    }
}
