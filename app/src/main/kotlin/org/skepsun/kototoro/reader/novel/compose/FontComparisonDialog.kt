package org.skepsun.kototoro.reader.novel.compose

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.skepsun.kototoro.R
import org.skepsun.kototoro.reader.novel.NovelReaderSettings

@Composable
internal fun FontComparisonDialog(
    text: String, current: NovelReaderSettings, apply: (NovelReaderSettings) -> Unit, close: () -> Unit,
) {
    val paragraph = remember(text) { text.lineSequence().firstOrNull { it.isNotBlank() }?.trim()?.take(480).orEmpty() }
    var draft by remember(current) { mutableStateOf(current) }
    var original by remember { mutableStateOf(false) }
    val shown = if (original) current else draft
    AlertDialog(onDismissRequest = close, title = { Text(stringResource(R.string.font_on_page)) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(original, { original = true }, { Text(stringResource(R.string.font_before)) })
                FilterChip(!original, { original = false }, { Text(stringResource(R.string.font_after)) })
            }
            Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainer) {
                Text(paragraph, Modifier.fillMaxWidth().padding(horizontal = shown.marginHorizontal.dp, vertical = 12.dp),
                    fontFamily = rememberNovelReaderFontFamily(shown.font), fontSize = shown.fontSizeSp.sp,
                    lineHeight = (shown.fontSizeSp * shown.lineSpacing).sp, maxLines = 7, overflow = TextOverflow.Ellipsis)
            }
            NovelReaderFontOptionRow(draft.font, { original = false; draft = draft.copy(font = it) })
            Text(stringResource(R.string.novel_font_size))
            Slider(draft.fontSizeSp, { original = false; draft = draft.copy(fontSizeSp = it) }, valueRange = NovelReaderSettings.FONT_SIZE_RANGE)
            Text(stringResource(R.string.novel_line_spacing))
            Slider(draft.lineSpacing, { original = false; draft = draft.copy(lineSpacing = it) }, valueRange = NovelReaderSettings.LINE_SPACING_RANGE)
            Text(stringResource(R.string.novel_margin_horizontal))
            Slider(draft.marginHorizontal.toFloat(), { original = false; draft = draft.copy(marginHorizontal = it.toInt()) },
                valueRange = NovelReaderSettings.MARGIN_RANGE.let { it.first.toFloat()..it.last.toFloat() })
        }
    }, confirmButton = { TextButton({ apply(draft.normalized()) }) { Text(stringResource(R.string.font_use)) } },
        dismissButton = { TextButton(close) { Text(stringResource(R.string.cancel)) } })
}
