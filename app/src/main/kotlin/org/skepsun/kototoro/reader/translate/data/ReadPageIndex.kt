package org.skepsun.kototoro.reader.translate.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.util.LruCache
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

internal data class QuotePageKey(val source: String, val id: Long, val url: String)
internal fun org.skepsun.kototoro.parsers.model.ContentPage.quotePageKey() = QuotePageKey(source.name, id, url)

internal data class QuotePage(val chapter: Long, val page: Int, val quote: String)
private data class PageLocation(val work: Long, val chapter: Long, val page: Int)

@Singleton
class ReadPageIndex @Inject constructor(@ApplicationContext context: Context) :
    SQLiteOpenHelper(context, "read-page-quotes.db", null, 1) {
    private val seen = LruCache<QuotePageKey, PageLocation>(160)
    private val recognized = LruCache<QuotePageKey, String>(96)

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE pages (work INTEGER, chapter INTEGER, page INTEGER, body TEXT NOT NULL, folded TEXT NOT NULL, PRIMARY KEY(work,chapter,page))")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    @Synchronized internal fun visible(id: QuotePageKey, work: Long, chapter: Long, page: Int) {
        val place = PageLocation(work, chapter, page)
        seen.put(id, place)
        recognized.remove(id)?.let { write(place, it) }
    }

    @Synchronized internal fun recognize(id: QuotePageKey, text: String) {
        val short = text.trim().take(16384)
        if (short.isEmpty()) return
        val place = seen.get(id)
        if (place == null) recognized.put(id, short) else write(place, short)
    }

    @Synchronized internal fun forget(id: QuotePageKey) { seen.remove(id); recognized.remove(id) }
    @Synchronized internal fun clearQuotes() {
        seen.evictAll()
        recognized.evictAll()
        writableDatabase.delete("pages", null, null)
    }
    private fun write(place: PageLocation, text: String) {
        val values = ContentValues().apply {
            put("work", place.work); put("chapter", place.chapter); put("page", place.page)
            put("body", text); put("folded", text.lowercase(Locale.ROOT))
        }
        writableDatabase.insertWithOnConflict("pages", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    internal fun search(work: Long, phrase: String): List<QuotePage> {
        val needle = phrase.trim().lowercase(Locale.ROOT)
        if (needle.length < 2) return emptyList()
        return readableDatabase.rawQuery("SELECT chapter,page,body,instr(folded,?) FROM pages WHERE work=? AND instr(folded,?)>0 ORDER BY chapter,page LIMIT 60",
            arrayOf(needle, work.toString(), needle)).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    val text = cursor.getString(2)
                    val start = (cursor.getInt(3) - 46).coerceIn(0, text.length)
                    add(QuotePage(cursor.getLong(0), cursor.getInt(1), text.substring(start, minOf(start + 170, text.length))))
                }
            }
        }
    }
}
