package org.skepsun.kototoro.search.ui.compose

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import coil3.compose.AsyncImage
import kotlinx.coroutines.flow.collectLatest
import org.skepsun.kototoro.R
import org.skepsun.kototoro.core.model.getTitle
import org.skepsun.kototoro.core.nav.AppRouter
import org.skepsun.kototoro.parsers.model.Content
import org.skepsun.kototoro.parsers.model.ContentSource
import org.skepsun.kototoro.parsers.util.runCatchingCancellable
import org.skepsun.kototoro.search.discovery.DiscoveryFormat

@Composable
internal fun AvailableEditions(format: DiscoveryFormat, router: AppRouter, viewModel: SearchHomeViewModel = hiltViewModel()) {
    val groups = remember(format) { mutableStateListOf<Pair<ContentSource, List<Content>>>() }
    var loading by remember(format) { mutableStateOf(true) }
    var attempt by remember(format) { mutableIntStateOf(0) }
    var failed by remember(format) { mutableStateOf(false) }
    val context = LocalContext.current
    LaunchedEffect(format, attempt) {
        viewModel.releaseSources.sourceChanges().collectLatest {
            groups.clear()
            failed = false
            loading = true
            val result = runCatchingCancellable {
                viewModel.releaseSources.availableEditions(format).collect { group ->
                    val index = groups.indexOfFirst { it.first == group.first }
                    if (index < 0) groups.add(group) else groups[index] = group
                }
            }
            failed = result.isFailure
            loading = false
        }
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        groups.forEach { (source, works) ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text(source.getTitle(context), style = MaterialTheme.typography.titleMedium)
                TextButton({ router.openList(source, null, null) }) { Text(stringResource(R.string.discovery_catalog)) }
            }
            works.forEach { work ->
                Surface(onClick = { router.openDetails(work) }, shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        if (work.coverUrl != null) AsyncImage(work.coverUrl, null, Modifier.size(42.dp, 56.dp), contentScale = ContentScale.Crop)
                        Column {
                            Text(work.title, style = MaterialTheme.typography.titleSmall, maxLines = 2,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            Text(stringResource(if (format in listOf(DiscoveryFormat.ANIME, DiscoveryFormat.MOVIES, DiscoveryFormat.SERIES))
                                R.string.popular_catalog_episode_count else R.string.popular_catalog_chapter_count, work.chapters.orEmpty().size),
                                style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (!loading && groups.isEmpty()) Text(stringResource(if (failed) R.string.catalog_sources_incomplete else R.string.popular_catalog_sources_empty))
        if (!loading) TextButton({ attempt++ }) { Text(stringResource(R.string.retry)) }
    }
}
