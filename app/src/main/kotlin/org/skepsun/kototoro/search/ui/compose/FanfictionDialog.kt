package org.skepsun.kototoro.search.ui.compose

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.skepsun.kototoro.R
import org.skepsun.kototoro.core.nav.AppRouter
import org.skepsun.kototoro.parsers.util.runCatchingCancellable
import org.skepsun.kototoro.search.discovery.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FanfictionDialog(model: SearchHomeViewModel, router: AppRouter, close: () -> Unit) {
    var fandom by rememberSaveable { mutableStateOf("") }
    var pairing by rememberSaveable { mutableStateOf("") }
    var language by rememberSaveable { mutableStateOf("") }
    var exclude by rememberSaveable { mutableStateOf("") }
    var words by rememberSaveable { mutableStateOf("") }
    val context = androidx.compose.ui.platform.LocalContext.current
    val preferences = remember { context.getSharedPreferences("amuratsu_discovery", android.content.Context.MODE_PRIVATE) }
    var minutes by rememberSaveable { mutableStateOf("") }
    var pace by rememberSaveable { mutableStateOf(preferences.getInt("wordsPerMinute", 200).takeIf { it > 0 }?.toString() ?: "200") }
    var complete by rememberSaveable { mutableStateOf(false) }
    var active by remember { mutableStateOf<FanfictionFilter?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    val budget = minutes.toIntOrNull()?.takeIf { it in 1..5000 }?.let { time -> pace.toIntOrNull()?.takeIf { it in 1..2000 }?.times(time) }
    val filter = FanfictionFilter(fandom, pairing, exclude, language, budget?.let { "<$it" } ?: words, complete)
    val response by key(active, attempt) { produceState<Result<List<DiscoveryTitle>>?>(null) {
        active?.let { value = runCatchingCancellable { model.fanfiction(it) } }
    } }
    ModalBottomSheet(onDismissRequest = close, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        LazyColumn(Modifier.fillMaxWidth().fillMaxHeight(.85f).imePadding().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            item { Text(stringResource(R.string.fanfiction), style = MaterialTheme.typography.headlineSmall) }
            if (active == null) {
                item { OutlinedTextField(fandom, { fandom = it }, label = { Text(stringResource(R.string.fandom)) }, singleLine = true) }
                item { OutlinedTextField(pairing, { pairing = it }, label = { Text(stringResource(R.string.pairing)) }, singleLine = true) }
                item { OutlinedTextField(exclude, { exclude = it }, label = { Text(stringResource(R.string.exclude_ff_tags)) }, singleLine = true) }
                item { OutlinedTextField(language, { language = it }, label = { Text(stringResource(R.string.ff_lang_code)) }, singleLine = true) }
                item { OutlinedTextField(words, { words = it }, label = { Text(stringResource(R.string.ff_words)) }, placeholder = { Text("1000–5000") }, singleLine = true) }
                item { Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(minutes, { minutes = it.filter(Char::isDigit).take(4) }, Modifier.weight(1f), label = { Text(stringResource(R.string.ff_minutes)) }, singleLine = true)
                    OutlinedTextField(pace, { pace = it.filter(Char::isDigit).take(4); pace.toIntOrNull()?.takeIf { n -> n in 1..2000 }?.let { n ->
                        preferences.edit().putInt("wordsPerMinute", n).apply()
                    } }, Modifier.weight(1f), label = { Text(stringResource(R.string.ff_wpm)) }, singleLine = true)
                } }
                item { Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(complete, { complete = it }); Text(stringResource(R.string.ff_complete)) } }
                item { Button({ active = filter.copy(words = words.replace('–', '-')) }) { Text(stringResource(R.string.search)) } }
            } else {
                item { TextButton({ active = null }) { Text(stringResource(R.string.catalog_release_filter_edit)) } }
                when {
                    response == null -> item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                    response?.isFailure == true -> item {
                        Text(stringResource(R.string.ff_archive_unavailable))
                        Row {
                            TextButton({ attempt++ }) { Text(stringResource(R.string.retry)) }
                            TextButton({ router.openExternalBrowser(requireNotNull(active).url().toString()) }) { Text("AO3 ↗") }
                        }
                    }
                    response?.getOrNull().isNullOrEmpty() -> item { Text(stringResource(R.string.nothing_found)) }
                    else -> items(response?.getOrNull().orEmpty(), key = { it.url.orEmpty() }) { title ->
                        DiscoveryTitleRow(title, editShelves = { router.showFavoriteDialog(title.libraryContent()) }) {
                            title.url?.let { router.openExternalBrowser(it) }
                        }
                    }
                }
            }
        }
    }
}
