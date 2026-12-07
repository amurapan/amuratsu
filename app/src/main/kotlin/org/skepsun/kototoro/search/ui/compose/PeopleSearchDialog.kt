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
import org.skepsun.kototoro.tracking.discovery.domain.EntityType
import org.skepsun.kototoro.tracking.discovery.domain.TrackingEntitySearchResult

@Composable
internal fun PeopleSearchDialog(query: String, viewModel: SearchHomeViewModel, router: AppRouter, close: () -> Unit) {
    var type by remember { mutableStateOf(EntityType.PERSON) }
    var retry by remember { mutableIntStateOf(0) }
    val result by key(type, retry) { produceState<Result<List<TrackingEntitySearchResult>>?>(null) {
        value = runCatchingCancellable { viewModel.people(query, type) }
    } }
    AlertDialog(onDismissRequest = close, title = { Text(query) }, text = {
        Column {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(type == EntityType.PERSON, { type = EntityType.PERSON }, { Text(stringResource(R.string.discovery_person)) })
                FilterChip(type == EntityType.CHARACTER, { type = EntityType.CHARACTER }, { Text(stringResource(R.string.discovery_character)) })
            }
            if (result == null) LinearProgressIndicator(Modifier.fillMaxWidth())
            else if (result?.isFailure == true) TextButton({ retry++ }) { Text(stringResource(R.string.retry)) }
            else if (result?.getOrNull().isNullOrEmpty()) Text(stringResource(R.string.nothing_found))
            else LazyColumn(Modifier.heightIn(max = 400.dp)) {
                items(result?.getOrNull().orEmpty(), key = { it.remoteId }) { p ->
                    TextButton({ close(); router.openTrackingEntityDetails(p.service, p.entityType, p.remoteId, p.name, p.altName, p.coverUrl, p.url) }) {
                        Text(listOfNotNull(p.name, p.altName).distinct().joinToString(" · "))
                    }
                }
            }
        }
    }, confirmButton = { TextButton(close) { Text(stringResource(R.string.close)) } })
}
