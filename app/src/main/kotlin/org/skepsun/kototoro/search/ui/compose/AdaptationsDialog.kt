package org.skepsun.kototoro.search.ui.compose

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.skepsun.kototoro.R
import org.skepsun.kototoro.core.nav.AppRouter
import org.skepsun.kototoro.parsers.util.runCatchingCancellable
import org.skepsun.kototoro.search.discovery.*

@Composable
internal fun AdaptationsDialog(item: DiscoveryTitle, model: SearchHomeViewModel, router: AppRouter, onFind: (String, DiscoveryFormat) -> Unit, close: () -> Unit) {
    var retry by remember { mutableIntStateOf(0) }
    var expand by remember(item) { mutableStateOf(false) }
    val response by key(item, retry, expand) { produceState<Result<FamilyEditions>?>(null) {
        value = runCatchingCancellable { model.family(item, expand) }
    } }
    val family = response?.getOrNull()
    val credits by produceState<Map<Pair<Boolean, Long>, String>>(emptyMap(), family) {
        family?.let { value = runCatchingCancellable { model.editionCredits(it.editions) }.getOrDefault(emptyMap()) }
    }
    var byDate by remember { mutableStateOf(true) }
    var reveal by remember { mutableStateOf(false) }
    var other by remember { mutableStateOf<DiscoveryTitle?>(null) }
    other?.let { title ->
        DiscoveryTitleSheet(title, router, { other = null }, onFind)
        return
    }
    AlertDialog(onDismissRequest = close, title = { Text(stringResource(R.string.discovery_adaptations)) }, text = {
        LazyColumn(Modifier.heightIn(max = 460.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item.continuation()?.let { mark -> item {
                if (!reveal) TextButton({ reveal = true }) { Text(stringResource(R.string.adaptation_after, mark.lastEpisode)) }
                else {
                    Text(stringResource(R.string.adaptation_next, mark.part, mark.volume))
                    TextButton({ router.openExternalBrowser("https://forums.j-novel.club/topic/2652/ascendance-of-a-bookworm-general-discussion/436?page=19") }) { Text("J-Novel Club ↗") }
                }
            } }
            item { Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                FilterChip(byDate, { byDate = true }, { Text(stringResource(R.string.adaptation_by_date)) })
                FilterChip(!byDate, { byDate = false }, { Text(stringResource(R.string.adaptation_by_relation)) })
            } }
            if (response == null) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            else if (response?.isFailure == true) item { TextButton({ retry++ }) { Text(stringResource(R.string.retry)) } }
            else {
                val editions = family?.ordered(byDate).orEmpty()
                if (editions.isEmpty()) item { Text(stringResource(R.string.nothing_found)) }
                if (!expand && editions.any { it.title.format == item.format && it.order in setOf(0, 2) }) item {
                    TextButton({ expand = true }) { Text(stringResource(R.string.catalog_follow_sequels)) }
                }
                items(editions, key = { it.title.url.orEmpty() }) { edition ->
                    val credit = edition.title.trackingId?.let { credits[(edition.title.format == DiscoveryFormat.ANIME) to it] }
                    DiscoveryTitleRow(edition.title.copy(credit = listOfNotNull(edition.relationship, credit, edition.date.take(4)).filter(String::isNotBlank).joinToString(" · ")),
                        editShelves = { router.showFavoriteDialog(edition.title.libraryContent()) }) { other = edition.title }
                }
            }
        }
    }, confirmButton = { TextButton(close) { Text(stringResource(R.string.close)) } })
}
