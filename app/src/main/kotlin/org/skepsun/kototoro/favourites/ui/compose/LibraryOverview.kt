package org.skepsun.kototoro.favourites.ui.compose

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch
import org.skepsun.kototoro.R
import org.skepsun.kototoro.core.model.FavouriteCategory
import org.skepsun.kototoro.core.nav.AppRouter
import org.skepsun.kototoro.favourites.ui.container.FavouritesContainerViewModel
import org.skepsun.kototoro.parsers.model.Content

@Composable
internal fun LibraryOverview(
    model: FavouritesContainerViewModel,
    router: AppRouter,
    padding: PaddingValues,
    open: (Content) -> Unit,
) {
    val library by model.overviewState.collectAsStateWithLifecycle()
    val categories by model.overviewAllCategories.collectAsStateWithLifecycle()
    val shelves = remember(categories) { categories.filter { it.isVisibleInLibrary } }
    var choice by rememberSaveable { mutableLongStateOf(FavouriteCategory.NO_ID) }
    val current = shelves.find { it.id == choice }?.id ?: FavouriteCategory.NO_ID
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    androidx.activity.compose.BackHandler(searching) { searching = false; query = "" }
    val shelfRows = library.visibleIdsByCategory[current].orEmpty()
    val context = androidx.compose.ui.platform.LocalContext.current
    val coverFiles by remember(context) { org.skepsun.kototoro.favourites.data.FavouriteCategoryCoverStore(context)
        .observeCoverFiles() }.collectAsStateWithLifecycle(emptyMap())
    val smartStore = remember(context) { SmartShelves(context) }
    var smartShelves by remember { mutableStateOf(smartStore.list()) }
    var smartName by rememberSaveable { mutableStateOf<String?>(null) }
    val smart = smartShelves.firstOrNull { it.name == smartName }
    val journal = remember(context) { LibraryJournal(context) }
    var revision by remember { mutableIntStateOf(0) }
    LaunchedEffect(journal) { journal.changes().collect { revision++ } }
    val artworkPrefs = remember(context) { context.getSharedPreferences("library_artwork", android.content.Context.MODE_PRIVATE) }
    var artworkRevision by remember { mutableIntStateOf(0) }
    var volumeCovers by remember { mutableStateOf(artworkPrefs.getBoolean("volume", false)) }
    var options by remember { mutableStateOf(false) }
    var mode by rememberSaveable { mutableStateOf("") }
    var rule by rememberSaveable { mutableIntStateOf(0) }
    var noteId by rememberSaveable { mutableStateOf<Long?>(null) }
    val rows = remember(shelfRows, library.rowsByEntityId, rule, query, smart) {
        shelfRows.filter { id ->
            val row = library.rowsByEntityId.getValue(id)
            if (smart != null && !smart.accepts(row, smartStore::hasAudio)) return@filter false
            if (query.isNotBlank() && listOfNotNull(row.resolvedTitle, row.title, row.altTitle, row.author)
                .none { it.contains(query.trim(), ignoreCase = true) }) return@filter false
            when (rule) {
                1 -> row.newChapters > 0
                2 -> row.isDownloaded
                3 -> {
                    val total = row.progressTotalChapters
                    val read = row.progressPercent
                    total != null && total > 0 && read != null && read > 0 && read < 1 &&
                        kotlin.math.ceil((1.0 - read) * total - 0.00001) <= 3
                }
                else -> true
            }
        }
    }
    val scope = rememberCoroutineScope()
    fun resolve(id: Long, action: (Content) -> Unit) {
        scope.launch { model.resolveOverviewContents(listOf(id)).firstOrNull()?.let(action) }
    }
    val memberships = remember(library.membershipsByCategory, categories) {
        buildMap<Long, MutableList<String>> {
            for (shelf in categories) for (entry in library.membershipsByCategory[shelf.id].orEmpty()) {
                getOrPut(entry.entityId, ::mutableListOf).add(shelf.title)
            }
        }
    }
    noteId?.let { id ->
        ReadingNoteDialog(id, library.rowsByEntityId[id]?.resolvedTitle.orEmpty(), journal) { noteId = null }
    }
    if (mode == "notes") {
        androidx.activity.compose.BackHandler { mode = "" }
        Column(Modifier.fillMaxSize().padding(padding)) {
            TextButton({ mode = "" }) { Text(stringResource(R.string.library_shelves)) }
            org.skepsun.kototoro.notes.ui.AppNotesRoute(PaddingValues(0.dp), router, Modifier.weight(1f))
        }
        return
    }
    if (mode == "queue") QueueDialog(journal, library.rowsByEntityId, { resolve(it, open) }) { mode = "" }
    val loader = remember(context) { dagger.hilt.android.EntryPointAccessors.fromApplication(
        context.applicationContext, org.skepsun.kototoro.core.BaseApp.BaseAppEntryPoint::class.java,
    ).imageLoader() }
    if (mode == "postcard") MonthPostcardDialog(rows.mapNotNull(library.rowsByEntityId::get), loader) { mode = "" }
    if (mode == "calendar") LibraryCalendarDialog(model, rows.mapNotNull(library.rowsByEntityId::get), { resolve(it, open) }) { mode = "" }
    if (mode == "pair") PairPickDialog(rows.mapNotNull(library.rowsByEntityId::get), { resolve(it, open) }) { mode = "" }
    val ruleLabels = listOf(R.string.discovery_all, R.string.library_fresh, R.string.library_on_device, R.string.library_almost_done)
    if (mode == "artwork" && current != FavouriteCategory.NO_ID) {
        val key = "shelf/$current"
        var chosen by remember(current) { mutableStateOf(artworkPrefs.getString(key, "").orEmpty().split(',').mapNotNull(String::toLongOrNull)
            .filter { it in shelfRows }) }
        val artworkRows = remember(shelfRows, library.rowsByEntityId) { shelfRows.mapNotNull(library.rowsByEntityId::get)
            .filter { !it.resolvedCoverUrl.isNullOrBlank() } }
        AlertDialog(onDismissRequest = { mode = "" }, title = { Text(stringResource(R.string.shelf_pick_art)) }, text = {
            Column {
                Text(stringResource(R.string.shelf_art_count, chosen.size))
                androidx.compose.foundation.lazy.LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(artworkRows, key = { it.entityId }) { row ->
                        TextButton(onClick = {
                            chosen = if (row.entityId in chosen) chosen - row.entityId else chosen + row.entityId
                        }, enabled = chosen.size < 4 || row.entityId in chosen) {
                            AsyncImage(row.resolvedCoverUrl, null, Modifier.size(36.dp), contentScale = ContentScale.Crop)
                            Checkbox(row.entityId in chosen, null)
                            Text(row.resolvedTitle, maxLines = 2)
                        }
                    }
                }
            }
        }, confirmButton = { TextButton({ artworkPrefs.edit().putString(key, chosen.joinToString(",")).apply(); artworkRevision++; mode = "" }) {
            Text(stringResource(R.string.done))
        } }, dismissButton = { TextButton({ mode = "" }) { Text(stringResource(R.string.cancel)) } })
    }
    if (mode == "smart") SmartShelfDialog(smart, save = { rule ->
        smartShelves = smartShelves.filter { it.name != smartName && it.name != rule.name } + rule
        smartStore.save(smartShelves); smartName = rule.name; choice = FavouriteCategory.NO_ID; mode = ""
    }, remove = {
        smartShelves = smartShelves.filter { it.name != smartName }
        smartStore.save(smartShelves); smartName = null; mode = ""
    }, close = { mode = "" })
    if (mode == "trip") TripDownloads(rows, model::resolveOverviewContents, { mode = "" })
    if (mode == "rules") AlertDialog(onDismissRequest = { mode = "" }, title = { Text(stringResource(R.string.library_smart_rules)) },
        text = { Column { ruleLabels.forEachIndexed { index, label ->
            TextButton({ rule = index; mode = "" }) { Text(stringResource(label)) }
        } } }, confirmButton = { TextButton({ mode = "" }) { Text(stringResource(R.string.close)) } })
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 12.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.library_shelves), style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.weight(1f))
                IconButton({ searching = !searching; if (!searching) query = "" }) {
                    Icon(androidx.compose.ui.res.painterResource(R.drawable.ic_search), stringResource(R.string.search))
                }
                IconButton(onClick = router::showImportDialog) {
                    Icon(androidx.compose.ui.res.painterResource(R.drawable.ic_add), stringResource(R.string.import_file))
                }
                ShelfFileActions(router, shelves.find { it.id == current }?.title ?: stringResource(R.string.library_shelves),
                    export = { model.resolveOverviewContents(rows) }) { load, save ->
                    Box {
                        IconButton(onClick = { options = true }) {
                            Icon(androidx.compose.ui.res.painterResource(R.drawable.ic_more_vert), stringResource(R.string.library_tools))
                        }
                        var advanced by remember(options) { mutableStateOf(false) }
                        DropdownMenu(options, onDismissRequest = { options = false }) {
                            @Composable
                            fun entry(label: Int, action: () -> Unit) = DropdownMenuItem(
                                text = { Text(stringResource(label)) }, onClick = { options = false; action() })
                            entry(R.string.library_queue) { mode = "queue" }
                            entry(R.string.shelf_rule_build) { mode = "smart" }
                            entry(R.string.library_edit_shelves, router::openFavoriteCategories)
                            entry(R.string.shelf_export, save)
                            entry(R.string.shelf_import, load)
                            if (!advanced) {
                                DropdownMenuItem(text = { Text(stringResource(R.string.show_more)) },
                                    onClick = { advanced = true })
                            } else {
                                if (current != FavouriteCategory.NO_ID) entry(R.string.shelf_pick_art) { mode = "artwork" }
                                DropdownMenuItem(text = { Text(stringResource(R.string.volume_covers)) }, trailingIcon = {
                                    Checkbox(volumeCovers, null)
                                }, onClick = {
                                    volumeCovers = !volumeCovers
                                    artworkPrefs.edit().putBoolean("volume", volumeCovers).apply()
                                    options = false
                                })
                                entry(R.string.library_smart_rules) { mode = "rules" }
                                entry(R.string.trip_title) { mode = "trip" }
                                entry(R.string.library_notes_scenes) { mode = "notes" }
                                entry(R.string.library_pair) { mode = "pair" }
                                entry(R.string.library_calendar) { mode = "calendar" }
                                entry(R.string.month_card) { mode = "postcard" }
                                entry(R.string.library_full_view) { router.openFavorites() }
                            }
                        }
                    }
                }
            }
            if (searching) OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.search)) }, singleLine = true)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item {
                    FilterChip(current == FavouriteCategory.NO_ID, { choice = FavouriteCategory.NO_ID; smartName = null },
                        { Text(stringResource(R.string.discovery_all) + " · " + library.totalCount) })
                }
                items(smartShelves, key = { "rule/${it.name}" }) { item ->
                    FilterChip(smartName == item.name, {
                        smartName = item.name.takeUnless { smartName == it }; choice = FavouriteCategory.NO_ID; rule = 0
                    }, { Text(item.name) })
                }
                items(shelves, key = { it.id }) { shelf ->
                    FilterChip(current == shelf.id, { choice = shelf.id; smartName = null },
                        { Text(shelf.title.orEmpty() + " · " + (library.categoryCounts[shelf.id] ?: 0)) },
                        leadingIcon = {
                            val selectedArt = remember(shelf.id, artworkRevision, library.visibleIdsByCategory, library.rowsByEntityId) {
                                val members = library.visibleIdsByCategory[shelf.id].orEmpty()
                                artworkPrefs.getString("shelf/${shelf.id}", "").orEmpty().split(',').mapNotNull(String::toLongOrNull)
                                    .filter { it in members }.mapNotNull { library.rowsByEntityId[it]?.resolvedCoverUrl }
                            }
                            val custom = coverFiles[shelf.id].takeIf { selectedArt.isEmpty() }
                            if (custom != null) AsyncImage(custom, null, Modifier.size(28.dp), contentScale = ContentScale.Crop)
                            else {
                                val covers = selectedArt.ifEmpty { remember(shelf.id, library.rowsByEntityId, library.visibleIdsByCategory) {
                                    library.visibleIdsByCategory[shelf.id].orEmpty().asSequence().mapNotNull { library.rowsByEntityId[it]?.resolvedCoverUrl }.take(4).toList()
                                } }
                                if (covers.size == 1) AsyncImage(covers[0], null, Modifier.size(28.dp), contentScale = ContentScale.Crop)
                                else if (covers.isNotEmpty()) Column {
                                    covers.chunked(2).forEach { pair -> Row { pair.forEach { cover ->
                                        AsyncImage(cover, null, Modifier.size(14.dp), contentScale = ContentScale.Crop)
                                    } } }
                                }
                            }
                        })
                }
            }
            if (rule != 0) InputChip(selected = true, onClick = { rule = 0 }, label = { Text(stringResource(ruleLabels[rule])) })
            if (rows.isEmpty()) {
                Text(stringResource(R.string.nothing_found), Modifier.padding(vertical = 20.dp))
                TextButton(onClick = { model.clearLibraryQuery(); model.resetFilters(); rule = 0; choice = FavouriteCategory.NO_ID }) {
                    Text(stringResource(R.string.library_show_all))
                }
            } else key(current) {
                LazyVerticalGrid(GridCells.Adaptive(112.dp), Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(top = 6.dp, bottom = 12.dp)) {
                    items(rows.size, key = { rows[it] }) { index ->
                        val id = rows[index]
                        val row = library.rowsByEntityId.getValue(id)
                        val artwork by produceState<String?>(null, id, volumeCovers, row.progressPercent) {
                            value = if (volumeCovers && (row.progressPercent ?: 0f) > 0f) model.currentVolumeCover(id) else null
                        }
                        Column {
                            Surface(onClick = { resolve(id, open) }, shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                                Column {
                                    Box(Modifier.fillMaxWidth().aspectRatio(.72f), contentAlignment = Alignment.Center) {
                                        val art = when {
                                            row.cinemaKind != null -> R.drawable.discover_movies
                                            row.contentType?.name?.contains("VIDEO") == true -> R.drawable.discover_anime
                                            row.contentType?.name?.contains("NOVEL") == true -> R.drawable.discover_books
                                            else -> R.drawable.discover_manga
                                        }
                                        coil3.compose.AsyncImage(art, null,
                                            Modifier.matchParentSize(), contentScale = ContentScale.Crop)
                                        (artwork ?: row.resolvedCoverUrl)?.let { AsyncImage(it, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop) }
                                    }
                                    Text(row.resolvedTitle, Modifier.padding(8.dp), maxLines = 2,
                                        overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
                                }
                            }
                            val note = remember(id, revision) { journal.reason(id) }
                            if (note.isNotBlank()) Text(note, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 4.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(modifier = Modifier.weight(1f), onClick = { resolve(id, router::showFavoriteDialog) }, contentPadding = PaddingValues(horizontal = 4.dp)) {
                                Text(memberships[id].orEmpty().joinToString(" · ").ifBlank { stringResource(R.string.discovery_choose_shelf) },
                                    maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
                            }
                            IconButton(onClick = { noteId = id }) {
                                Icon(androidx.compose.ui.res.painterResource(R.drawable.ic_more_vert), stringResource(R.string.library_reading_tools))
                            }
                            }
                        }
                    }
                }
            }
        }
    }
}
