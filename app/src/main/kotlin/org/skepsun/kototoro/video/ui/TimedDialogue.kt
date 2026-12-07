package org.skepsun.kototoro.video.ui

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.skepsun.kototoro.R
import org.skepsun.kototoro.parsers.util.await
import org.skepsun.kototoro.video.domain.PlaybackSubtitle

internal data class Dialogue(val start: Long, val end: Long, val text: String)
private val time = Regex("""(?:(\d+):)?(\d{1,2}):(\d{2})[.,](\d{3})""")
private fun parseTime(value: String): Long? {
    val groups = time.matchEntire(value.trim())?.groupValues ?: return null
    return (groups[1].toLongOrNull() ?: 0L) * 3_600_000 + groups[2].toLong() * 60_000 + groups[3].toLong() * 1000 + groups[4].toLong()
}

internal fun parseDialogue(data: String): List<Dialogue> = buildList {
    val lines = data.removePrefix("\uFEFF").replace("\r", "").lines()
    var i = 0
    val markup = Regex("<[^>]+>")
    while (i < lines.size) {
        val timing = lines[i++].split("-->", limit = 2)
        if (timing.size != 2) continue
        val start = parseTime(timing[0]) ?: continue
        val end = parseTime(timing[1].trim().substringBefore(' ')) ?: continue
        val label = buildString {
            while (i < lines.size && lines[i].isNotBlank()) {
                if (isNotEmpty()) append('\n')
                append(lines[i++].replace(markup, ""))
            }
        }
        if (end > start && label.isNotBlank()) add(Dialogue(start, end, label))
    }
}.sortedBy { it.start }

internal fun List<Dialogue>.at(position: Long): Dialogue? {
    val found = binarySearchBy(position) { it.start }
    return getOrNull(if (found >= 0) found else -found - 2)?.takeIf { position < it.end }
}

internal suspend fun loadDialogue(context: Context, client: OkHttpClient, track: PlaybackSubtitle): List<Dialogue> = withContext(Dispatchers.IO) {
    val uri = requireNotNull(track.uri)
    fun read(input: java.io.InputStream) = input.bufferedReader().use { reader ->
        buildString {
            val buffer = CharArray(8192)
            while (true) {
                val count = reader.read(buffer)
                if (count <= 0) break
                require(length + count <= 2_097_152)
                append(buffer, 0, count)
            }
        }
    }
    val raw = when (uri.scheme) {
        "https", "http" -> {
            val request = Request.Builder().url(uri.toString()).apply { track.headers.forEach { (key, value) -> header(key, value) } }.build()
            client.newCall(request).await().use { check(it.isSuccessful); read(it.body.byteStream()) }
        }
        "content", "file" -> read(requireNotNull(context.contentResolver.openInputStream(uri)))
        else -> error("Unsupported subtitle location")
    }
    parseDialogue(raw).also { require(it.isNotEmpty()) }
}

@Composable
internal fun DialogueSyncDialog(lines: List<Dialogue>, position: Long, onSync: (Dialogue) -> Unit, reset: () -> Unit, close: () -> Unit) {
    var query by remember { mutableStateOf("") }
    var chosen by remember { mutableStateOf<Dialogue?>(null) }
    val nearest = remember(lines, position) { lines.indices.minByOrNull { kotlin.math.abs(lines[it].start - position) } ?: 0 }
    val shown = remember(lines, query, nearest) {
        if (query.isEmpty()) lines.subList((nearest - 6).coerceAtLeast(0), (nearest + 7).coerceAtMost(lines.size))
        else lines.filter { it.text.contains(query, true) }.take(100)
    }
    AlertDialog(onDismissRequest = close, title = { Text(stringResource(R.string.sync_dialogue)) }, text = {
        Column {
            OutlinedTextField(query, { query = it }, singleLine = true, label = { Text(stringResource(R.string.search)) })
            LazyColumn(Modifier.heightIn(max = 260.dp)) { items(shown) { line ->
                FilterChip(chosen == line, { chosen = line }, { Text(line.text) })
            } }
            TextButton(reset) { Text(stringResource(R.string.reset)) }
        }
    }, confirmButton = { TextButton({ chosen?.let(onSync) }, enabled = chosen != null) { Text(stringResource(R.string.sync_heard_now)) } },
        dismissButton = { TextButton(close) { Text(stringResource(R.string.close)) } })
}
