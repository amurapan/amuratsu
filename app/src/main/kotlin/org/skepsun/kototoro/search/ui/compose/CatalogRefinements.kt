package org.skepsun.kototoro.search.ui.compose

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.skepsun.kototoro.R
import org.skepsun.kototoro.search.discovery.DiscoveryTitle
import java.util.Locale

internal data class CatalogLimits(
    val minutes: Int? = null, val text: String? = null, val audio: String? = null, val subs: String? = null,
) {
    fun accepts(title: DiscoveryTitle, wordsPerMinute: Int?): Boolean {
        val duration = title.minutes ?: title.words?.let { words -> wordsPerMinute?.takeIf { it > 0 }?.let { (words + it - 1) / it } }
        return (minutes == null || duration != null && duration <= minutes) &&
            (text == null || text in title.textLanguages) && (audio == null || audio in title.audioLanguages) &&
            (subs == null || subs in title.subtitleLanguages)
    }
}

@Composable
internal fun CatalogRefinements(
    rows: List<DiscoveryTitle>, initial: CatalogLimits, speed: Int?, accept: (CatalogLimits, Int?) -> Unit, close: () -> Unit,
) {
    var draft by remember { mutableStateOf(initial) }
    var wpm by remember { mutableStateOf(speed?.toString().orEmpty()) }
    AlertDialog(onDismissRequest = close, title = { Text(stringResource(R.string.catalog_limits)) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            if (rows.any { it.minutes != null || it.words != null }) {
                Text(stringResource(R.string.catalog_time_budget))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(15, 30, 60, 120).forEach { mins ->
                        FilterChip(draft.minutes == mins, { draft = draft.copy(minutes = mins.takeUnless { it == draft.minutes }) }, { Text("$mins") })
                    }
                }
            }
            if (rows.any { it.words != null }) OutlinedTextField(wpm, { wpm = it.filter(Char::isDigit).take(3) },
                label = { Text(stringResource(R.string.catalog_reading_speed)) }, singleLine = true)
            @Composable fun languages(label: Int, values: List<String>, selected: String?, change: (String?) -> Unit) {
                if (values.isNotEmpty()) {
                    Text(stringResource(label))
                    values.distinct().sorted().forEach { tag ->
                        FilterChip(selected == tag, { change(tag.takeUnless { selected == tag }) },
                            { Text(Locale.forLanguageTag(tag).displayLanguage.ifBlank { tag }) })
                    }
                }
            }
            languages(R.string.catalog_text_lang, rows.flatMap { it.textLanguages }, draft.text) { draft = draft.copy(text = it) }
            languages(R.string.catalog_audio_lang, rows.flatMap { it.audioLanguages }, draft.audio) { draft = draft.copy(audio = it) }
            languages(R.string.catalog_sub_lang, rows.flatMap { it.subtitleLanguages }, draft.subs) { draft = draft.copy(subs = it) }
        }
    }, confirmButton = { TextButton({ accept(draft, wpm.toIntOrNull()?.coerceIn(1, 999)); close() }) { Text(stringResource(R.string.done)) } },
        dismissButton = { TextButton({ accept(CatalogLimits(), speed); close() }) { Text(stringResource(R.string.library_show_all)) } })
}
