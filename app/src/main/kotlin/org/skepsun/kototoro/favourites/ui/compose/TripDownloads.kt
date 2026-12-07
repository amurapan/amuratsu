package org.skepsun.kototoro.favourites.ui.compose

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.skepsun.kototoro.R
import org.skepsun.kototoro.core.db.MangaDatabase
import org.skepsun.kototoro.core.db.entity.toContentChapters
import org.skepsun.kototoro.core.model.getContentType
import org.skepsun.kototoro.core.model.isLocal
import org.skepsun.kototoro.download.ui.worker.DownloadTask
import org.skepsun.kototoro.download.ui.worker.DownloadWorker
import org.skepsun.kototoro.download.ui.worker.ExecutionChapterRef
import org.skepsun.kototoro.local.data.DownloadReceipts
import org.skepsun.kototoro.local.data.LocalMangaRepository
import org.skepsun.kototoro.parsers.model.Content
import org.skepsun.kototoro.parsers.model.ContentChapter
import org.skepsun.kototoro.parsers.model.ContentType
import org.skepsun.kototoro.parsers.util.runCatchingCancellable
import org.skepsun.kototoro.video.data.VideoDownloadIndex

internal data class TripRelease(val work: Content, val chapter: ContentChapter, val minutes: Int, val bytes: Long)

@HiltViewModel
internal class TripViewModel @Inject constructor(
    private val db: MangaDatabase, private val saved: LocalMangaRepository, private val receipts: DownloadReceipts,
    private val videos: VideoDownloadIndex, private val scheduler: DownloadWorker.Scheduler, @ApplicationContext private val context: Context,
) : ViewModel() {
    suspend fun candidates(works: List<Content>) = withContext(Dispatchers.IO) {
        val ordered = works.filterNot { it.isLocal }.distinctBy { it.id }
        val byWork = ordered.mapNotNull { work ->
            val history = db.getHistoryDao().find(work.id)
            val all = work.chapters.orEmpty().ifEmpty { db.getChaptersDao().findAll(work.id).toContentChapters() }
            if (all.isEmpty()) return@mapNotNull null
            val active = all.firstOrNull { it.id == history?.chapterId }
            val branch = active?.branch ?: all.first().branch
            val chapters = all.filter { it.branch == branch }.sortedWith(compareBy({ it.volume }, { it.number }))
            val from = chapters.indexOfFirst { it.id == active?.id }.coerceAtLeast(0)
            val type = work.source.getContentType()
            val baseMinutes = when (type) { ContentType.VIDEO -> 24; ContentType.NOVEL -> 15; else -> 7 }
            val completed = history?.let { it.percent * chapters.size } ?: 0f
            val spent = if (completed >= 1f) db.getReadingRecordDao().observeTotalDuration(work.id).first() else 0L
            val minutes = if (spent > 0) (spent / 60000.0 / completed).toInt().coerceIn(1, 240) else baseMinutes
            val local = saved.findSavedContent(work)
            val existing = local?.manga?.chapters.orEmpty().mapTo(mutableSetOf()) { it.id }
            val lengths = mutableListOf<Long>()
            if (local != null) existing.forEach { id ->
                receipts.find(local.toUri().toString(), id)?.bytes?.takeIf { it > 0 }?.let(lengths::add)
            }
            if (type == ContentType.VIDEO) for (id in videos.getDownloadedChapterIds(work.id)) {
                existing.add(id)
                videos.getUri(work.id, id)?.let { uri ->
                    com.hippo.unifile.UniFile.fromUri(context, uri)?.length()?.takeIf { it > 0 }?.let(lengths::add)
                }
            }
            val conservative = when (type) { ContentType.VIDEO -> 420; ContentType.NOVEL -> 2; else -> 22 } * 1048576L
            val bytes = if (lengths.isEmpty()) conservative else (lengths.sorted()[lengths.size / 2] * 1.15).toLong()
            chapters.drop(from).filter { it.id !in existing }.take(30).map { TripRelease(work, it, minutes, bytes) }
        }.filter { it.isNotEmpty() }
        // Alternate formats first, then titles. A long series cannot fill the whole trip on its own.
        val groups = byWork.groupBy { it.first().work.source.getContentType() }.values.toList()
        val streams = buildList { for (title in 0 until (groups.maxOfOrNull { it.size } ?: 0)) for (group in groups) group.getOrNull(title)?.let(::add) }
        buildList { for (i in 0 until (streams.maxOfOrNull { it.size } ?: 0)) for (stream in streams) stream.getOrNull(i)?.let(::add) }
    }

    suspend fun schedule(choices: List<TripRelease>) {
        scheduler.schedule(choices.groupBy { it.work.id }.values.map { selected ->
            val work = selected.first().work
            work to DownloadTask(mangaId = work.id, isPaused = false, isSilent = false,
                chaptersIds = selected.map { it.chapter.id }.toLongArray(),
                chapterRefs = selected.map { ExecutionChapterRef.fromChapter(it.chapter) },
                destination = null, format = null, allowMeteredNetwork = false)
        })
    }
}

@Composable
internal fun TripDownloads(ids: List<Long>, resolve: suspend (Collection<Long>) -> List<Content>, close: () -> Unit,
    model: TripViewModel = hiltViewModel()) {
    var hours by rememberSaveable { mutableStateOf("2") }
    var budget by rememberSaveable { mutableStateOf("512") }
    var failed by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val options by produceState<List<TripRelease>?>(null, ids) {
        value = runCatchingCancellable { model.candidates(resolve(ids.take(40))) }.getOrElse { failed = true; emptyList() }
    }
    val selection = remember(hours, budget, options) {
        var time = ((hours.replace(',', '.').toDoubleOrNull() ?: 0.0).coerceIn(0.0, 168.0) * 60).toInt()
        var bytes = (budget.toLongOrNull() ?: 0L).coerceIn(0L, 1_000_000L) * 1048576L
        options.orEmpty().filter { item ->
            (item.minutes <= time && item.bytes <= bytes).also { fits -> if (fits) { time -= item.minutes; bytes -= item.bytes } }
        }
    }
    AlertDialog(onDismissRequest = { if (!busy) close() }, title = { Text(stringResource(R.string.trip_title)) },
        text = { Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(hours, { hours = it.take(6) }, Modifier.weight(1f), singleLine = true, label = { Text(stringResource(R.string.trip_hours)) })
                OutlinedTextField(budget, { budget = it.take(8) }, Modifier.weight(1f), singleLine = true, label = { Text(stringResource(R.string.trip_mb)) })
            }
            Text(stringResource(R.string.trip_estimates), style = MaterialTheme.typography.bodySmall)
            if (failed) Text(stringResource(R.string.error), color = MaterialTheme.colorScheme.error)
            if (options == null) LinearProgressIndicator(Modifier.fillMaxWidth())
            else if (selection.isEmpty()) Text(stringResource(R.string.trip_empty))
            else {
                Text(stringResource(R.string.trip_summary, selection.sumOf { it.minutes }, (selection.sumOf { it.bytes } + 1048575L) / 1048576L))
                LazyColumn(Modifier.heightIn(max = 280.dp)) { items(selection) { row ->
                    Text("${row.work.title} · ${row.chapter.title?.ifBlank { null } ?: row.chapter.number}", Modifier.padding(vertical = 4.dp))
                } }
            }
        } }, confirmButton = { TextButton({
            busy = true
            scope.launch {
                try { runCatchingCancellable { model.schedule(selection) }.onSuccess { close() }.onFailure { failed = true } }
                finally { busy = false }
            }
        }, enabled = selection.isNotEmpty() && !busy) { Text(stringResource(R.string.download)) } },
        dismissButton = { TextButton(close, enabled = !busy) { Text(stringResource(R.string.cancel)) } })
}
