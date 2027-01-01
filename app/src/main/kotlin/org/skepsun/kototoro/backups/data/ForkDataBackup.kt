package org.skepsun.kototoro.backups.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/**
 * Amuratsu's own reader data lives outside the database, so a backup has to carry these stores explicitly.
 * Caches, download receipts, file grants and scheduled release watches are device-bound and stay out.
 */
internal val FORK_BACKUP_STORES = listOf(
    "amuratsu_library_journal", // queue, reading notes, snoozed titles
    "named_smart_shelves",
    "amuratsu_series_glossary",
    "amuratsu_track_catalog",
    "amuratsu_club",
    "amuratsu_discovery",
    "discovery_searches",
    "library_artwork",
    "playback_choices",
    "video_progress",
    "novel_reader_settings",
    "legado_book_store",
)

internal object ForkDataCodec {

    fun encode(stores: Map<String, Map<String, Any?>>): String {
        val root = JSONObject()
        for ((name, values) in stores) {
            val store = JSONObject()
            for ((key, value) in values) {
                val (type, json) = when (value) {
                    is String -> "s" to value
                    is Boolean -> "b" to value
                    is Int -> "i" to value
                    is Long -> "l" to value
                    is Float -> "f" to value.toDouble()
                    is Set<*> -> "S" to JSONArray(value.filterIsInstance<String>())
                    else -> continue
                }
                store.put(key, JSONArray().put(type).put(json))
            }
            root.put(name, store)
        }
        return root.toString()
    }

    /** Only known stores are returned: a crafted archive must not write into cookies or accounts. */
    fun decode(text: String): Map<String, Map<String, Any>> {
        val root = JSONObject(text)
        return FORK_BACKUP_STORES.filter(root::has).associateWith { name ->
            val store = root.getJSONObject(name)
            buildMap {
                for (key in store.keys()) {
                    val pair = store.getJSONArray(key)
                    val value: Any = when (pair.getString(0)) {
                        "s" -> pair.getString(1)
                        "b" -> pair.getBoolean(1)
                        "i" -> pair.getInt(1)
                        "l" -> pair.getLong(1)
                        "f" -> pair.getDouble(1).toFloat()
                        "S" -> pair.getJSONArray(1).let { array -> List(array.length(), array::getString).toSet() }
                        else -> continue
                    }
                    put(key, value)
                }
            }
        }
    }

    /** A merge keeps what is already on the device and only adds to it. */
    fun merge(local: Any?, incoming: Any): Any = when {
        local == null -> incoming
        local is Set<*> && incoming is Set<*> -> local + incoming
        else -> local
    }
}

internal fun Context.dumpForkData(): String = ForkDataCodec.encode(
    FORK_BACKUP_STORES.associateWith { getSharedPreferences(it, Context.MODE_PRIVATE).all },
)

internal fun Context.restoreForkData(text: String, replace: Boolean) {
    for ((name, values) in ForkDataCodec.decode(text)) {
        val prefs = getSharedPreferences(name, Context.MODE_PRIVATE)
        val local = prefs.all
        val editor = prefs.edit()
        if (replace) editor.clear()
        for ((key, value) in values) {
            editor.putAny(key, if (replace) value else ForkDataCodec.merge(local[key], value))
        }
        check(editor.commit()) { "Could not write $name" }
    }
}

private fun SharedPreferences.Editor.putAny(key: String, value: Any) {
    when (value) {
        is String -> putString(key, value)
        is Boolean -> putBoolean(key, value)
        is Int -> putInt(key, value)
        is Long -> putLong(key, value)
        is Float -> putFloat(key, value)
        is Set<*> -> putStringSet(key, value.filterIsInstanceTo(LinkedHashSet<String>()))
    }
}
