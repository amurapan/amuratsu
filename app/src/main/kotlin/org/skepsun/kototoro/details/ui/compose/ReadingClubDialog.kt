package org.skepsun.kototoro.details.ui.compose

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
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.skepsun.kototoro.R
import org.skepsun.kototoro.parsers.model.Content
import org.skepsun.kototoro.parsers.model.ContentChapter
import org.skepsun.kototoro.parsers.util.runCatchingCancellable
import java.util.UUID

@Serializable
internal data class ClubNote(val id: String, val chapter: Long, val volume: Int, val number: Float, val text: String)

@Serializable
internal data class ClubFile(val version: Int = 1, val work: Long, val url: String, val notes: List<ClubNote>)

internal fun ClubNote.reached(chapters: List<ContentChapter>, ids: Set<Long>): ContentChapter? {
    val exact = chapters.firstOrNull { it.id == chapter }
    val match = exact ?: chapters.singleOrNull { number > 0 && it.number == number && it.volume == volume }
    return match?.takeIf { it.id in ids }
}

@Composable
internal fun ReadingClubDialog(work: Content, read: Set<Long>, chapterTitle: (Long) -> String, close: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember(context) { context.getSharedPreferences("amuratsu_club", 0) }
    val chapters = work.chapters.orEmpty()
    val slot = work.id.toString()
    fun readFile() = prefs.getString(slot, null)?.let { runCatching { Json.decodeFromString<ClubFile>(it) }.getOrNull() }
        ?: ClubFile(work = work.id, url = work.publicUrl, notes = emptyList())
    var file by remember(slot) { mutableStateOf(readFile()) }
    var message by remember(slot) { mutableStateOf("") }
    var selected by remember(slot) { mutableStateOf<ContentChapter?>(null) }
    var composing by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf("") }
    fun merge(add: List<ClubNote>) {
        val current = readFile()
        val combined = (current.notes + add).distinctBy { it.id }
        require(combined.size <= 500)
        val updated = current.copy(notes = combined)
        prefs.edit().putString(slot, Json.encodeToString(updated)).apply()
        file = updated
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            runCatchingCancellable {
                val incoming = withContext(Dispatchers.IO) {
                    val bytes = requireNotNull(context.contentResolver.openInputStream(uri)).use { input ->
                        val out = java.io.ByteArrayOutputStream()
                        val buffer = ByteArray(8192)
                        var size = input.read(buffer)
                        while (size > 0) {
                            require(out.size() + size <= 1_048_576)
                            out.write(buffer, 0, size)
                            size = input.read(buffer)
                        }
                        out.toByteArray()
                    }
                    Json.decodeFromString<ClubFile>(bytes.decodeToString())
                }
                require(incoming.version == 1 && (incoming.work == work.id || work.publicUrl.isNotBlank() && incoming.url == work.publicUrl))
                require(incoming.notes.size <= 500 && incoming.notes.all { it.text.isNotBlank() && it.text.length <= 1500 &&
                    runCatching { UUID.fromString(it.id).toString() == it.id }.getOrDefault(false) && it.number.isFinite() })
                val previous = file.notes.size
                merge(incoming.notes)
                message = context.getString(R.string.club_imported, file.notes.size - previous)
            }.onFailure { message = context.getString(R.string.club_mismatch) }
        }
    }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            runCatchingCancellable { withContext(Dispatchers.IO) {
                val text = Json.encodeToString(file)
                requireNotNull(context.contentResolver.openOutputStream(uri, "wt")).bufferedWriter().use { it.write(text) }
            } }.onFailure { message = context.getString(R.string.shelf_file_error) }
        }
    }
    val visible = remember(file, chapters, read) { file.notes.mapNotNull { note -> note.reached(chapters, read)?.let { it to note } } }
    AlertDialog(onDismissRequest = close, title = { Text(stringResource(R.string.reading_club)) }, text = {
        LazyColumn(Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item { Row {
                TextButton({ importer.launch(arrayOf("application/json", "text/plain")) }) { Text(stringResource(R.string._import)) }
                TextButton({ exporter.launch("Amuratsu-club.json") }, enabled = file.notes.isNotEmpty()) { Text(stringResource(R.string.export)) }
            } }
            if (message.isNotEmpty()) item { Text(message) }
            if (read.isEmpty()) item { Text(stringResource(R.string.club_read_first)) }
            else item { TextButton({ composing = !composing }) { Text(stringResource(R.string.club_choose)) } }
            if (composing) items(chapters.filter { it.id in read }.distinctBy { it.id }, key = { it.id }) { chapter ->
                TextButton({ selected = chapter; composing = false }) { Text(chapterTitle(chapter.id)) }
            }
            selected?.let { chapter -> item {
                Text(chapterTitle(chapter.id))
                OutlinedTextField(draft, { draft = it.take(1500) }, label = { Text(stringResource(R.string.club_note)) })
                TextButton({ merge(listOf(ClubNote(UUID.randomUUID().toString(), chapter.id, chapter.volume, chapter.number, draft.trim())))
                    draft = ""; selected = null }, enabled = draft.isNotBlank() && file.notes.size < 500) { Text(stringResource(R.string.save)) }
            } }
            if (visible.size < file.notes.size) item { Text(stringResource(R.string.club_locked, file.notes.size - visible.size)) }
            items(visible, key = { it.second.id }) { (chapter, note) ->
                Column { Text(chapterTitle(chapter.id), style = MaterialTheme.typography.labelMedium); Text(note.text) }
            }
        }
    }, confirmButton = { TextButton(close) { Text(stringResource(R.string.close)) } })
}
