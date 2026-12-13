package org.skepsun.kototoro.search.ui.compose

import org.skepsun.kototoro.parsers.util.runCatchingCancellable
import org.skepsun.kototoro.search.discovery.libraryContent
import android.content.ClipData
import android.content.ClipboardManager
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import org.skepsun.kototoro.search.discovery.discoveryPicks
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import org.skepsun.kototoro.R
import org.skepsun.kototoro.core.nav.AppRouter
import org.skepsun.kototoro.search.discovery.DiscoveryFormat
import org.skepsun.kototoro.search.discovery.DiscoveryTitle

@Composable
internal fun isDiscoveryRussian() = LocalConfiguration.current.locales[0].language == "ru"

@Composable
internal fun DiscoveryTitleRow(
    title: DiscoveryTitle,
    shelves: List<String> = emptyList(),
    editShelves: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val russian = isDiscoveryRussian()
    Surface(onClick = onClick, color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(16.dp)) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(46.dp, 60.dp).clip(RoundedCornerShape(9.dp))) {
                coil3.compose.AsyncImage(title.format.art, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
                if (!title.cover.isNullOrBlank()) AsyncImage(title.cover, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title.title(russian), style = MaterialTheme.typography.titleMedium, maxLines = 2,
                    overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurface)
                Text(listOf(stringResource(title.format.label), title.credit).filter(String::isNotBlank).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (editShelves != null) {
                if (shelves.isEmpty()) IconButton(onClick = editShelves) {
                    Icon(painterResource(R.drawable.ic_heart_outline), stringResource(R.string.discovery_choose_shelf))
                } else TextButton(onClick = editShelves, modifier = Modifier.widthIn(max = 110.dp)) {
                    Text(shelves.joinToString(" · "), maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DiscoveryTitleSheet(
    item: DiscoveryTitle, router: AppRouter, onDismiss: () -> Unit,
    onFind: (String, DiscoveryFormat) -> Unit, onShuffle: (() -> Unit)? = null,
    bookEditions: List<DiscoveryTitle> = emptyList(), onEditionSelected: ((DiscoveryTitle) -> Unit)? = null,
) {
    val russian = isDiscoveryRussian()
    val context = LocalContext.current
    val journal = remember(context) { org.skepsun.kototoro.favourites.ui.compose.LibraryJournal(context) }
    var related by remember(item) { mutableStateOf<DiscoveryTitle?>(null) }
    related?.let { match ->
        DiscoveryTitleSheet(match, router, { related = null }, onFind)
        return
    }
    var choosingDate by remember(item) { mutableStateOf(false) }
    if (choosingDate) {
        val today = java.time.LocalDate.now()
        val picker = rememberDatePickerState(initialSelectedDateMillis = today.plusDays(7)
            .atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli())
        val until = picker.selectedDateMillis?.let { java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneOffset.UTC).toLocalDate() }
        DatePickerDialog(onDismissRequest = { choosingDate = false }, confirmButton = {
            TextButton(enabled = until != null && until > today, onClick = {
                until?.let { journal.snoozeUntil(item.libraryContent().id, it) }
                onDismiss()
            }) { Text(stringResource(R.string.done)) }
        }, dismissButton = { TextButton({ choosingDate = false }) { Text(stringResource(android.R.string.cancel)) } }) {
            DatePicker(picker)
        }
        return
    }
    val model: SearchHomeViewModel = androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel()
    val scope = rememberCoroutineScope()
    var openingBook by remember(item) { mutableStateOf(false) }
    var releases by remember(item) { mutableStateOf(false) }
    if (releases) {
        var attempt by remember(item) { mutableIntStateOf(0) }
        val result by key(item, attempt) { produceState<Result<org.skepsun.kototoro.home.data.PopularCatalogSources.Resolution>?>(null) {
            model.releaseSources.sourceChanges().collectLatest {
                value = null
                value = runCatchingCancellable { model.releaseSources.resolve(item) }
            }
        } }
        val resolution = result?.getOrNull()
        if (!resolution?.matches.isNullOrEmpty()) {
            org.skepsun.kototoro.details.ui.compose.CatalogCoverageDialog(resolution!!.matches,
                { model.chapterTester.checkChapter(it).message }, model.releaseSources::excerpt,
                { name -> model.releaseSources.setFormatPreference(item.format, name) },
                onOpen = { work, chapter ->
                    releases = false
                    onDismiss()
                    router.openReader(work, state = org.skepsun.kototoro.reader.ui.ReaderState(chapter.id, 0, 0))
                }, onDismiss = { releases = false })
        } else AlertDialog(onDismissRequest = { releases = false }, title = { Text(item.title(russian)) },
            text = {
                if (result == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                else Text(stringResource(when {
                    result?.isFailure == true || resolution?.incomplete == true -> R.string.catalog_sources_incomplete
                    resolution?.hasSources == true -> R.string.popular_catalog_sources_empty
                    else -> R.string.popular_catalog_no_sources
                }))
            }, confirmButton = { if (result != null) TextButton({ attempt++ }) { Text(stringResource(R.string.retry)) } },
            dismissButton = { TextButton({ releases = false }) { Text(stringResource(R.string.close)) } })
        return
    }
    var editions by remember(item) { mutableStateOf(false) }
    if (editions) {
        AdaptationsDialog(item, androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel(), router, onFind) { editions = false }
        return
    }
    val neighbours = remember(item) {
        discoveryPicks.asSequence().filter { it.format != item.format && !journal.hidden(it.libraryContent().id) }
            .map { it to it.genres.intersect(item.genres.toSet()) }.filter { it.second.isNotEmpty() }
            .sortedByDescending { it.second.size }.distinctBy { it.first.format }.take(2).toList()
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 22.dp, end = 22.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(item.format.label), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
            Text(item.title(russian), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            if (item.alternate.isNotBlank() && item.alternate != item.name) Text(if (russian) item.name else item.alternate,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (item.credit.isNotBlank()) Text(item.credit, style = MaterialTheme.typography.bodyMedium)
            if (bookEditions.size > 1 && onEditionSelected != null) {
                var choosing by remember { mutableStateOf(false) }
                Box {
                    TextButton({ choosing = true }) { Text(stringResource(R.string.catalog_book_editions, bookEditions.size)) }
                    DropdownMenu(choosing, { choosing = false }) {
                        val locale = LocalConfiguration.current.locales[0]
                        bookEditions.forEach { candidate ->
                            val id = candidate.url.orEmpty().substringAfterLast('/')
                            val languages = candidate.textLanguages.joinToString(", ") { tag ->
                                java.util.Locale.forLanguageTag(tag).getDisplayLanguage(locale)
                            }
                            val medium = if (candidate.isAudiobook) stringResource(R.string.catalog_audio_edition) else ""
                            DropdownMenuItem(text = { Text(listOf("Gutenberg #$id", medium, languages).filter(String::isNotBlank).joinToString(" · ")) },
                                onClick = { choosing = false; onEditionSelected(candidate) }, enabled = candidate != item)
                        }
                    }
                }
            }
            item.trackingId?.let { id ->
                if (item.format == DiscoveryFormat.ANIME) StreamingServices(id, router)
                TextButton({ editions = true }) { Text(stringResource(R.string.discovery_adaptations)) }
                OutlinedButton(onClick = {
                    onDismiss()
                    router.openTrackingSiteDetails(org.skepsun.kototoro.scrobbling.common.domain.model.ScrobblerService.SHIKIMORI,
                        id, item.url, popularCatalog = true)
                }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.details)) }
            }
            val editionId = org.skepsun.kototoro.core.parser.gutenberg.GutenbergSource.editionId(item.url)
            if (editionId != null && item.format == DiscoveryFormat.BOOKS && !item.isAudiobook) {
                Button(enabled = !openingBook, onClick = {
                    openingBook = true
                    scope.launch {
                        val book = runCatchingCancellable { model.releaseSources.bookEdition(editionId) }.getOrNull()
                        openingBook = false
                        if (book != null) {
                            onDismiss()
                            router.openReader(book)
                        } else releases = true
                    }
                }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.discovery_read)) }
                if (openingBook) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            Button(onClick = { releases = true }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.catalog_releases_for_title))
            }
            TextButton(onClick = { onFind(item.title(russian), item.format) }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.discovery_source_search))
            }
            OutlinedButton(onClick = { router.showFavoriteDialog(item.libraryContent()) }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.discovery_choose_shelf))
            }
            if (item.title(russian) != item.name) TextButton(onClick = { onFind(item.name, item.format) }) {
                Text(stringResource(R.string.discovery_original))
            }
            val url = item.url?.takeIf { it.startsWith("https://") }
            if (url != null) OutlinedButton(onClick = { router.openExternalBrowser(url) }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.discovery_info))
            }
            if (neighbours.isNotEmpty()) {
                Text(stringResource(R.string.discovery_cross_format), style = MaterialTheme.typography.titleMedium)
                neighbours.forEach { (candidate, shared) ->
                    val tags = shared.mapNotNull(genreLabels::get).map { stringResource(it) }
                    TextButton(onClick = { related = candidate }) {
                        Text(listOf(candidate.title(russian), stringResource(candidate.format.label), tags.joinToString(", ")).joinToString(" · "))
                    }
                }
            }
            if (item in discoveryPicks) TextButton(onClick = { choosingDate = true }) {
                Text(stringResource(R.string.catalog_snooze_until))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = {
                    router.shareLink(listOfNotNull(item.title(russian), url).joinToString("\n"), item.title(russian))
                }) { Text(stringResource(R.string.share)) }
                TextButton(onClick = {
                    context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(
                        ClipData.newPlainText(context.getString(R.string.discovery_copy), item.title(russian)),
                    )
                }) { Text(stringResource(R.string.discovery_copy)) }
                if (onShuffle != null) TextButton(onClick = onShuffle) { Text(stringResource(R.string.discovery_another)) }
            }
        }
    }
}
