package org.skepsun.kototoro.favourites.ui.compose

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.text.DateFormat
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date
import kotlinx.coroutines.flow.collect
import org.skepsun.kototoro.R
import org.skepsun.kototoro.favourites.domain.LibraryRelease
import org.skepsun.kototoro.favourites.domain.library.FavouriteCardRow
import org.skepsun.kototoro.favourites.ui.container.FavouritesContainerViewModel

@Composable
internal fun LibraryCalendarDialog(
    model: FavouritesContainerViewModel, rows: List<FavouriteCardRow>, open: (Long) -> Unit, close: () -> Unit,
) {
    var start by remember { mutableStateOf(LocalDate.now()) }
    var retry by remember { mutableIntStateOf(0) }
    val events = remember(start, retry, rows) { mutableStateListOf<LibraryRelease>() }
    val errors = remember(start, retry, rows) { mutableStateListOf<String>() }
    var loading by remember(start, retry, rows) { mutableStateOf(true) }
    val byId = remember(rows) { rows.associateBy { it.displayMangaId } }
    LaunchedEffect(start, retry, rows) {
        val works = model.resolveSelectedContents(rows.map { it.entityId })
        model.releaseCalendar.week(works, start, ZoneId.systemDefault()).collect { batch ->
            events.addAll(batch.events)
            batch.failedProvider?.let { if (it !in errors) errors.add(it) }
        }
        loading = false
    }
    AlertDialog(onDismissRequest = close, title = { Text(stringResource(R.string.library_calendar)) }, text = {
        Column {
            Row {
                TextButton({ start = start.minusWeeks(1) }) { Text("‹") }
                Text(start.toString(), Modifier.weight(1f).padding(10.dp))
                TextButton({ start = start.plusWeeks(1) }) { Text("›") }
            }
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (!loading && events.isEmpty()) Text(stringResource(R.string.library_no_dates))
            if (errors.isNotEmpty()) TextButton({ retry++ }) { Text(stringResource(R.string.retry) + " · " + errors.joinToString()) }
            LazyColumn(Modifier.heightIn(max = 380.dp)) {
                items(events.distinct().sortedBy { it.whenMs }) { event ->
                    val row = byId[event.work]
                    if (row != null) TextButton({ close(); open(row.entityId) }) {
                        Column(Modifier.fillMaxWidth()) {
                            Text(row.resolvedTitle, style = MaterialTheme.typography.titleSmall)
                            Text(listOf(DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(event.whenMs)),
                                stringResource(if (event.original) R.string.library_original_date else R.string.library_source_date), event.label).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }, confirmButton = { TextButton(close) { Text(stringResource(R.string.close)) } })
}
