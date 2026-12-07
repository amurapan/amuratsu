package org.skepsun.kototoro.details.ui.compose

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.skepsun.kototoro.R
import org.skepsun.kototoro.core.model.getContentType
import org.skepsun.kototoro.local.data.ReleaseAttachments
import org.skepsun.kototoro.parsers.model.Content
import org.skepsun.kototoro.parsers.model.ContentType
import org.skepsun.kototoro.parsers.util.runCatchingCancellable

@Composable
internal fun ReleaseAttachmentDialog(work: Content, files: ReleaseAttachments, title: (Long) -> String, close: () -> Unit) {
    var selection by rememberSaveable(work.id) { mutableStateOf<Long?>(null) }
    var busy by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var revision by remember { mutableIntStateOf(0) }
    var filter by rememberSaveable { mutableStateOf("") }
    val type = work.source.getContentType()
    val scope = rememberCoroutineScope()
    val select = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val chapter = selection
        if (uri != null && chapter != null) scope.launch {
            busy = true
            try {
                failed = runCatchingCancellable { files.attach(work.id, chapter, type, uri) }.isFailure
                revision++
            } finally { busy = false }
        }
    }
    AlertDialog(onDismissRequest = { if (!busy) close() }, title = { Text(stringResource(R.string.release_attach_file)) },
        text = { Column {
            OutlinedTextField(filter, { filter = it }, label = { Text(stringResource(R.string.search)) }, singleLine = true)
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (failed) Text(stringResource(R.string.release_file_invalid), color = MaterialTheme.colorScheme.error)
            LazyColumn(Modifier.heightIn(max = 390.dp)) {
                items(work.chapters.orEmpty().filter { filter.isBlank() || title(it.id).contains(filter, true) }, key = { it.id }) { chapter ->
                    val linked = remember(work.id, chapter.id, revision) { files.uri(work.id, chapter.id) != null }
                    Row(Modifier.fillMaxWidth()) {
                        TextButton({ selection = chapter.id; select.launch(when (type) {
                            ContentType.VIDEO, ContentType.HENTAI_VIDEO -> arrayOf("video/*")
                            ContentType.NOVEL, ContentType.HENTAI_NOVEL -> arrayOf("application/epub+zip", "application/octet-stream", "application/zip")
                            else -> arrayOf("application/zip", "application/vnd.comicbook+zip", "application/x-cbz", "application/octet-stream")
                        }) }, enabled = !busy, modifier = Modifier.weight(1f)) { Text(title(chapter.id)) }
                        if (linked) TextButton({ files.detach(work.id, chapter.id); revision++ }, enabled = !busy) {
                            Text(stringResource(R.string.release_detach))
                        }
                    }
                }
            }
        } }, confirmButton = { TextButton(close, enabled = !busy) { Text(stringResource(R.string.close)) } })
}
