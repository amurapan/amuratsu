package org.skepsun.kototoro.reader.ui.compose

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import org.skepsun.kototoro.R
import org.skepsun.kototoro.core.model.getTitle
import org.skepsun.kototoro.parsers.model.Content
import org.skepsun.kototoro.parsers.model.ContentChapter
import org.skepsun.kototoro.parsers.util.runCatchingCancellable
import org.skepsun.kototoro.reader.ui.ReaderActivity
import org.skepsun.kototoro.reader.ui.pager.ReaderPage

@Composable
internal fun AlternatePageChooser(page: ReaderPage, host: ReaderActivity) {
    var open by remember(page.readerKey) { mutableStateOf(false) }
    if (!open) {
        TextButton({ open = true }) { Text(stringResource(R.string.reader_alternate)) }
        return
    }
    val matches by produceState<List<Pair<Content, ContentChapter>>?>(null, page.readerKey) {
        value = runCatchingCancellable { host.alternativesForPage(page) }.getOrDefault(emptyList())
    }
    val context = LocalContext.current
    AlertDialog(onDismissRequest = { open = false }, title = { Text(stringResource(R.string.reader_alternate)) },
        text = { Column {
            if (matches == null) LinearProgressIndicator()
            else if (matches.isNullOrEmpty()) Text(stringResource(R.string.reader_no_alternate))
            else matches.orEmpty().forEach { (work, chapter) ->
                TextButton({ host.openAlternative(work, chapter, page.index); open = false }) {
                    Text(listOfNotNull(work.source.getTitle(context), chapter.title, chapter.scanlator ?: chapter.branch)
                        .joinToString(" · "))
                }
            }
        } }, confirmButton = { TextButton({ open = false }) { Text(stringResource(R.string.close)) } })
}
