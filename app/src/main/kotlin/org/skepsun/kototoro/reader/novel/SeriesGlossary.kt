package org.skepsun.kototoro.reader.novel

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import org.json.JSONObject
import org.skepsun.kototoro.R
import org.skepsun.kototoro.reader.novel.tts.model.Token

internal data class GlossaryLinks(val terms: Regex?, val open: (String) -> Unit)
internal val LocalGlossaryLinks = staticCompositionLocalOf<GlossaryLinks?> { null }

internal class SeriesGlossary(context: Context) {
    var revision by mutableIntStateOf(0)
        private set
    fun terms(book: Long): Regex? {
        val labels = entries(book).keys().asSequence().filter(String::isNotBlank).sortedByDescending(String::length).toList()
        return if (labels.isEmpty()) null else Regex(labels.joinToString("|", "(?<![\\p{L}\\p{N}])(?:", ")(?![\\p{L}\\p{N}])", transform = Regex::escape))
    }
    private val prefs = context.getSharedPreferences("amuratsu_series_glossary", Context.MODE_PRIVATE)
    private fun entries(book: Long) = JSONObject(prefs.getString(book.toString(), "{}") ?: "{}")
    fun lookup(book: Long, term: String) = entries(book).optJSONObject(term)
    fun save(book: Long, term: String, meaning: String, pronunciation: String) = synchronized(prefs) {
        val words = entries(book)
        if (meaning.isBlank() && pronunciation.isBlank()) words.remove(term)
        else words.put(term, JSONObject().put("note", meaning.trim()).put("voice", pronunciation.trim()))
        prefs.edit { putString(book.toString(), words.toString()) }; revision++
    }

    fun spoken(book: Long, tokens: List<Token>): List<Token> {
        val words = entries(book)
        val voices = words.keys().asSequence().map { it to words.getJSONObject(it).optString("voice") }
            .filter { it.second.isNotBlank() }.toMap()
        if (voices.isEmpty()) return tokens
        val pattern = Regex(voices.keys.sortedByDescending(String::length).joinToString("|", "(?<![\\p{L}\\p{N}])(?:", ")(?![\\p{L}\\p{N}])", transform = Regex::escape))
        return tokens.map { token ->
            val spoken = pattern.replace(token.text) { voices.getValue(it.value) }
            if (token.text == spoken) token else token.copy(text = spoken)
        }
    }
}

@Composable
internal fun SeriesGlossaryDialog(book: Long, term: String, glossary: SeriesGlossary, close: () -> Unit) {
    val entry = remember(book, term) { glossary.lookup(book, term) }
    var note by rememberSaveable(book, term) { mutableStateOf(entry?.optString("note").orEmpty()) }
    var voice by rememberSaveable(book, term) { mutableStateOf(entry?.optString("voice").orEmpty()) }
    AlertDialog(onDismissRequest = close, title = { Text(term) }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(note, { note = it.take(600) }, label = { Text(stringResource(R.string.glossary_meaning)) })
            OutlinedTextField(voice, { voice = it.take(120) }, label = { Text(stringResource(R.string.glossary_voice)) }, singleLine = true)
        }
    }, confirmButton = { TextButton({ glossary.save(book, term, note, voice); close() }) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(close) { Text(stringResource(R.string.cancel)) } })
}
