package org.skepsun.kototoro.search.ui.compose

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import org.skepsun.kototoro.R
import org.skepsun.kototoro.core.nav.AppRouter
import org.skepsun.kototoro.parsers.util.runCatchingCancellable

@Composable
internal fun StreamingServices(id: Long, router: AppRouter, model: SearchHomeViewModel = hiltViewModel()) {
    var expanded by remember(id) { mutableStateOf(false) }
    var attempt by remember(id) { mutableIntStateOf(0) }
    Column {
        TextButton({ expanded = !expanded }) { Text(stringResource(R.string.official_streaming_services)) }
        if (expanded) {
            val result by key(id, attempt) { produceState<Result<List<Pair<String, String>>>?>(null) {
                value = runCatchingCancellable { model.streamingServices(id) }
            } }
            when {
                result == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
                result?.isFailure == true -> TextButton({ attempt++ }) { Text(stringResource(R.string.retry)) }
                result?.getOrNull().isNullOrEmpty() -> Text(stringResource(R.string.streaming_no_listings))
                else -> result?.getOrNull().orEmpty().forEach { (name, url) ->
                    TextButton({ router.openExternalBrowser(url) }) { Text(name) }
                }
            }
        }
    }
}
