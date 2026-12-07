package org.skepsun.kototoro.details.ui.compose

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.skepsun.kototoro.R
import org.skepsun.kototoro.core.model.getTitle
import org.skepsun.kototoro.parsers.model.Content
import org.skepsun.kototoro.parsers.model.ContentChapter
import org.skepsun.kototoro.video.ui.isMarkedExtra
import java.text.DateFormat
import java.util.Date

private data class CoverageKey(val volume: Int, val number: Float, val edition: String?, val extra: Long?)

private fun ContentChapter.coverageKey() =
    if (number > 0 && !isMarkedExtra(title.orEmpty())) CoverageKey(volume, number, null, null)
    else CoverageKey(volume, number, source.name, id)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CatalogCoverageDialog(
    matches: List<Content>,
    check: suspend (ContentChapter) -> String,
    prefer: (String) -> Unit,
    onOpen: (Content, ContentChapter) -> Unit,
    onDismiss: () -> Unit,
) {
    val editions = remember(matches) { matches.associateWith { work -> work.chapters.orEmpty().groupBy { it.coverageKey() } } }
    val keys = remember(editions) {
        editions.values.flatMap { it.keys }.distinct().sortedWith(compareBy({ it.edition != null }, { it.volume }, { it.number }))
    }
    var filter by rememberSaveable { mutableStateOf("") }
    var selected by remember(editions) { mutableStateOf<CoverageKey?>(null) }
    var preferred by remember { mutableStateOf<String?>(null) }
    val visible = remember(filter, keys) {
        if (filter.isBlank()) keys else keys.filter { key -> editions.values.any { rows ->
            rows[key].orEmpty().any { it.numberString() == filter.trim() || it.title.orEmpty().contains(filter.trim(), true) }
        } }
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val probes = remember(editions) { mutableStateMapOf<Pair<String, Long>, String?>() }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(.84f).padding(horizontal = 16.dp)) {
            Text(stringResource(R.string.catalog_compare_editions), style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(filter, { filter = it }, Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.catalog_release_filter)) }, singleLine = true)
            LazyColumn(contentPadding = PaddingValues(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(visible, key = { it.toString() }) { key ->
                    val sample = editions.values.firstNotNullOf { it[key]?.firstOrNull() }
                    val heading = listOfNotNull(sample.volumeString(), sample.numberString(), sample.title?.takeIf(String::isNotBlank)).joinToString(" · ")
                    Column {
                        Surface(onClick = { selected = if (selected == key) null else key },
                            modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                            Column(Modifier.padding(12.dp)) {
                                Text(heading.ifBlank { stringResource(R.string.catalog_open_release) })
                                Text(editions.filterValues { key in it }.keys.joinToString(" · ") { it.source.getTitle(context) },
                                    style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        if (selected == key) editions.forEach { (work, releases) ->
                            Text(listOf(work.source.getTitle(context), work.source.locale).filter(String::isNotBlank).joinToString(" · "),
                                Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleSmall)
                            val chapters = releases[key].orEmpty()
                            if (chapters.isEmpty()) Text(stringResource(R.string.catalog_missing_release), style = MaterialTheme.typography.bodySmall)
                            chapters.forEach { chapter ->
                                listOfNotNull(chapter.branch, chapter.scanlator).distinct().joinToString(" · ").takeIf(String::isNotBlank)?.let { Text(it) }
                                val id = work.source.name to chapter.id
                                Row {
                                    TextButton(onClick = { onOpen(work, chapter) }) { Text(stringResource(R.string.catalog_open_release)) }
                                    TextButton(enabled = id !in probes || probes[id] != null, onClick = {
                                        probes[id] = null
                                        scope.launch {
                                            val message = check(chapter)
                                            probes[id] = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date()) + " · " + message
                                        }
                                    }) { Text(stringResource(R.string.catalog_check_release)) }
                                }
                                if (id in probes) {
                                    val message = probes[id]
                                    if (message == null) LinearProgressIndicator(Modifier.fillMaxWidth()) else Text(message)
                                }
                            }
                            if (chapters.isNotEmpty()) TextButton(onClick = { prefer(work.source.name); preferred = work.source.name }) {
                                Text(stringResource(if (preferred == work.source.name) R.string.catalog_prefer_done else R.string.catalog_prefer_format))
                            }
                        }
                    }
                }
            }
        }
    }
}
