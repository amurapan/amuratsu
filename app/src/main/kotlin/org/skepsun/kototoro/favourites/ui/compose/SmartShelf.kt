package org.skepsun.kototoro.favourites.ui.compose

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject
import org.skepsun.kototoro.R
import org.skepsun.kototoro.favourites.domain.library.FavouriteCardRow
import org.skepsun.kototoro.parsers.model.ContentState
import org.skepsun.kototoro.search.discovery.DiscoveryFormat

internal data class SmartShelf(val name: String, val format: DiscoveryFormat?, val remaining: Int?, val finished: Boolean, val audio: String) {
    fun accepts(row: FavouriteCardRow, sound: (FavouriteCardRow, String) -> Boolean): Boolean {
        val actual = when {
            row.cinemaKind?.name == "MOVIE" || row.sourceName.endsWith("INDEX_MOVIES") -> DiscoveryFormat.MOVIES
            row.cinemaKind != null || row.sourceName.endsWith("INDEX_SERIES") -> DiscoveryFormat.SERIES
            row.contentType?.name == "VIDEO" || row.sourceName.endsWith("INDEX_ANIME") -> DiscoveryFormat.ANIME
            row.sourceName.endsWith("INDEX_NOVELS") -> DiscoveryFormat.NOVELS
            row.contentType?.name == "NOVEL" -> DiscoveryFormat.BOOKS
            else -> DiscoveryFormat.MANGA
        }
        if (format != null && actual != format) return false
        if (finished && row.publicationState != ContentState.FINISHED) return false
        if (remaining != null) {
            val total = row.progressTotalChapters ?: return false
            val progress = row.progressPercent ?: return false
            if (total <= 0 || progress <= 0 || progress >= 1 || kotlin.math.ceil(total * (1.0 - progress) - 0.00001) > remaining) return false
        }
        return audio.isBlank() || sound(row, audio)
    }
}

internal class SmartShelves(context: Context) {
    private val store = context.getSharedPreferences("named_smart_shelves", Context.MODE_PRIVATE)
    private val tracks = context.getSharedPreferences("amuratsu_track_catalog", Context.MODE_PRIVATE)
    fun hasAudio(row: FavouriteCardRow, language: String): Boolean {
        val ids = row.localMangaIds + listOfNotNull(row.displayMangaId, row.entityId)
        return ids.any { id -> language in tracks.getStringSet("audio/$id", emptySet()).orEmpty() ||
            tracks.getStringSet("sources/$id", emptySet()).orEmpty().any { language in tracks.getStringSet("audio/$it", emptySet()).orEmpty() } }
    }
    fun list(): List<SmartShelf> {
        val array = JSONArray(store.getString("shelves", "[]"))
        return List(array.length()) { index ->
            val obj = array.getJSONObject(index)
            SmartShelf(obj.getString("name"), DiscoveryFormat.entries.find { it.name == obj.optString("type") },
                obj.optInt("remaining", 0).takeIf { it > 0 }, obj.optBoolean("finished"), obj.optString("audio"))
        }
    }
    fun save(items: List<SmartShelf>) {
        val array = JSONArray()
        items.forEach { rule -> array.put(JSONObject().put("name", rule.name).put("type", rule.format?.name)
            .put("remaining", rule.remaining).put("finished", rule.finished).put("audio", rule.audio)) }
        store.edit().putString("shelves", array.toString()).apply()
    }
}

@Composable
internal fun SmartShelfDialog(existing: SmartShelf?, save: (SmartShelf) -> Unit, remove: () -> Unit, close: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(existing?.name.orEmpty()) }
    var format by remember { mutableStateOf(existing?.format) }
    var remaining by rememberSaveable { mutableStateOf(existing?.remaining?.toString().orEmpty()) }
    var audio by rememberSaveable { mutableStateOf(existing?.audio.orEmpty()) }
    var finished by rememberSaveable { mutableStateOf(existing?.finished == true) }
    AlertDialog(onDismissRequest = close, title = { Text(stringResource(R.string.shelf_rule_build)) }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            OutlinedTextField(name, { name = it.take(64) }, label = { Text(stringResource(R.string.shelf_rule_name)) }, singleLine = true)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                items(DiscoveryFormat.entries.toList()) { item -> FilterChip(item == format, { format = item.takeUnless { format == item } }, { Text(stringResource(item.label)) }) }
            }
            OutlinedTextField(remaining, { remaining = it.filter(Char::isDigit).take(3) }, label = { Text(stringResource(R.string.shelf_rule_left)) }, singleLine = true)
            OutlinedTextField(audio, { audio = it.lowercase().filter(Char::isLetter).take(2) }, label = { Text(stringResource(R.string.shelf_rule_audio)) }, singleLine = true)
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Checkbox(finished, { finished = it }); Text(stringResource(R.string.shelf_rule_complete))
            }
            if (existing != null) TextButton(remove) { Text(stringResource(R.string.delete)) }
        }
    }, confirmButton = { TextButton({ save(SmartShelf(name.trim(), format, remaining.toIntOrNull(), finished, audio)) },
        enabled = name.isNotBlank() && (audio.isBlank() || audio.length == 2) && (remaining.isBlank() || (remaining.toIntOrNull() ?: 0) > 0)) {
        Text(stringResource(R.string.done))
    } }, dismissButton = { TextButton(close) { Text(stringResource(R.string.cancel)) } })
}
