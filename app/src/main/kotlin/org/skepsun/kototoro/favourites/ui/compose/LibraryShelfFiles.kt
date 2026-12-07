package org.skepsun.kototoro.favourites.ui.compose

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.skepsun.kototoro.R
import org.skepsun.kototoro.core.nav.AppRouter
import org.skepsun.kototoro.parsers.model.Content
import org.skepsun.kototoro.parsers.util.runCatchingCancellable
import org.skepsun.kototoro.search.discovery.*

@Composable
internal fun ShelfFileActions(
    router: AppRouter,
    name: String,
    export: (suspend () -> List<Content>)?,
    content: @Composable (() -> Unit, () -> Unit) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var imported by remember { mutableStateOf(emptyList<DiscoveryTitle>()) }
    val error = stringResource(R.string.shelf_file_error)
    val exportCurrent by rememberUpdatedState(export)
    fun errorToast() = Toast.makeText(context, error, Toast.LENGTH_LONG).show()
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            runCatchingCancellable {
                val titles = exportCurrent?.invoke().orEmpty()
                require(titles.size in 1..5000)
                withContext(Dispatchers.IO) {
                    val text = writeShelf(titles.map(Content::asPortableTitle), name)
                    requireNotNull(context.contentResolver.openOutputStream(uri, "wt")).bufferedWriter().use { it.write(text) }
                }
            }.onFailure { errorToast() }
        }
    }
    val load = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            runCatchingCancellable {
                withContext(Dispatchers.IO) {
                    val text = requireNotNull(context.contentResolver.openInputStream(uri)).bufferedReader().use { reader ->
                        val buffer = CharArray(8192)
                        buildString {
                            while (true) {
                                val count = reader.read(buffer)
                                if (count < 0) break
                                require(length + count <= 4_194_304)
                                append(buffer, 0, count)
                            }
                        }
                    }
                    readShelf(text)
                }
            }.onSuccess { imported = it }.onFailure { errorToast() }
        }
    }
    content({ load.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
        { create.launch("Amuratsu - ${name.take(70)}.json") })
    if (imported.isNotEmpty()) {
        val selected = remember(imported) { mutableStateMapOf<DiscoveryTitle, Boolean>() }
        AlertDialog(onDismissRequest = { imported = emptyList() }, title = { Text(stringResource(R.string.shelf_import)) },
            text = { LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(imported) { item ->
                    Surface(onClick = { selected[item] = selected[item] != true }, modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            Checkbox(selected[item] == true, onCheckedChange = null)
                            Column(Modifier.padding(8.dp)) {
                                Text(item.name)
                                Text(stringResource(item.format.label), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            } },
            confirmButton = { TextButton(enabled = selected.any { it.value }, onClick = {
                val works = selected.filterValues { it }.keys.map { it.libraryContent() }
                imported = emptyList()
                router.showFavoriteDialog(works)
            }) { Text(stringResource(R.string.discovery_choose_shelf)) } },
            dismissButton = { TextButton(onClick = { imported = emptyList() }) { Text(stringResource(R.string.cancel)) } })
    }
}
