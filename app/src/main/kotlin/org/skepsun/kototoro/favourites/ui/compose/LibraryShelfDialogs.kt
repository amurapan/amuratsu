package org.skepsun.kototoro.favourites.ui.compose

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.skepsun.kototoro.R
import org.skepsun.kototoro.favourites.domain.library.FavouriteCardRow
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

@Composable
internal fun QueueDialog(journal: LibraryJournal, rows: Map<Long, FavouriteCardRow>, open: (Long) -> Unit, close: () -> Unit) {
    var ids by remember(rows) { mutableStateOf(journal.queue().filter(rows::containsKey)) }
    val list = rememberLazyListState()
    val reorder = rememberReorderableLazyListState(list) { from, to ->
        val fromId = from.key as Long
        val toId = to.key as Long
        journal.changeQueue { old -> old.toMutableList().apply {
            val target = indexOf(toId)
            if (target >= 0 && remove(fromId)) add(target, fromId)
        } }
        ids = journal.queue().filter(rows::containsKey)
    }
    AlertDialog(onDismissRequest = close, title = { Text(stringResource(R.string.library_queue)) }, text = {
        Column {
            Text(stringResource(if (ids.isEmpty()) R.string.nothing_found else R.string.library_queue_hint))
            LazyColumn(state = list, modifier = Modifier.heightIn(max = 420.dp)) {
                items(ids, key = { it }) { id ->
                    ReorderableItem(reorder, key = id) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton({ close(); open(id) }, Modifier.weight(1f)) { Text(rows[id]?.resolvedTitle.orEmpty()) }
                            IconButton({ journal.changeQueue { it - id }; ids = ids - id }) {
                                Icon(Icons.Default.Close, stringResource(R.string.library_queue_remove))
                            }
                            Text("☰", Modifier.draggableHandle().padding(12.dp))
                        }
                    }
                }
            }
        }
    }, confirmButton = { TextButton(close) { Text(stringResource(R.string.close)) } })
}

@Composable
internal fun PairPickDialog(rows: List<FavouriteCardRow>, open: (Long) -> Unit, close: () -> Unit) {
    val choices = remember(rows) { rows.distinctBy { it.entityId }.shuffled().take(12) }
    var stage by rememberSaveable { mutableIntStateOf(1) }
    var first by rememberSaveable { mutableStateOf(longArrayOf()) }
    var second by rememberSaveable { mutableStateOf(longArrayOf()) }
    val selected = if (stage == 1) first else second
    val shown = if (stage < 3) choices else choices.filter { it.entityId in first && it.entityId in second }
    AlertDialog(onDismissRequest = close, title = { Text(stringResource(when (stage) {
        1 -> R.string.library_pair_first
        2 -> R.string.library_pair_second
        else -> R.string.library_pair_results
    })) }, text = {
        if (shown.isEmpty()) Text(stringResource(R.string.library_pair_empty)) else key(stage) {
            LazyColumn(Modifier.heightIn(max = 400.dp)) {
                items(shown, key = { it.entityId }) { row ->
                    Surface(onClick = {
                        val id = row.entityId
                        if (stage == 3) { close(); open(id) }
                        else {
                            val ids = (if (id in selected) selected.filterNot { it == id } else selected.toList() + id).toLongArray()
                            if (stage == 1) first = ids else second = ids
                        }
                    }) {
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (stage < 3) Checkbox(row.entityId in selected, onCheckedChange = null)
                            Text(row.resolvedTitle, Modifier.padding(start = 8.dp))
                        }
                    }
                }
            }
        }
    }, confirmButton = {
        TextButton({ if (stage < 3) stage++ else close() }) {
            Text(stringResource(when (stage) { 1 -> R.string.library_pass_phone; 2 -> R.string.library_pair_reveal; else -> R.string.close }))
        }
    })
}

@Composable
internal fun ReadingNoteDialog(id: Long, title: String, journal: LibraryJournal, close: () -> Unit) {
    var note by rememberSaveable(id) { mutableStateOf(journal.reason(id)) }
    val queued = remember(id) { id in journal.queue() }
    AlertDialog(onDismissRequest = close, title = { Text(title) }, text = {
        Column {
            OutlinedTextField(note, { note = it.take(320) }, label = { Text(stringResource(R.string.library_reason)) },
                placeholder = { Text(stringResource(R.string.library_note_hint)) })
            TextButton(onClick = {
                journal.changeQueue { if (queued) it - id else it + id }
                journal.saveReason(id, note)
                close()
            }) { Text(stringResource(if (queued) R.string.library_queue_remove else R.string.library_queue_add)) }
        }
    }, dismissButton = { TextButton(close) { Text(stringResource(R.string.cancel)) } },
        confirmButton = { TextButton({ journal.saveReason(id, note); close() }) { Text(stringResource(R.string.save)) } })
}
