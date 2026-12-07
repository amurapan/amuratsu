package org.skepsun.kototoro.local.epub

import java.io.File
import java.net.URI
import java.util.zip.ZipFile
import org.jsoup.Jsoup
import org.jsoup.nodes.Document

data class EpubFootnote(val marker: String, val before: String, val after: String, val body: String) {
    fun offsets(text: String): List<Int> {
        val positions = mutableListOf<Int>()
        var from = 0
        while (from < text.length) {
            val pos = text.indexOf(marker, from)
            if (pos < 0) break
            from = pos + marker.length
            val left = text.substring(maxOf(0, pos - 70), pos).trimEnd().takeLast(18)
            val right = text.substring(from, minOf(text.length, from + 70)).trimStart().take(18)
            if ((left.length >= 4 && before.endsWith(left)) || (right.length >= 4 && after.startsWith(right))) positions.add(pos)
        }
        return positions
    }
}

internal object EpubFootnotes {
    fun load(file: File, path: String): List<EpubFootnote> = ZipFile(file).use { archive ->
        val cache = mutableMapOf<String, Document>()
        var remaining = 4_000_000
        fun document(entryName: String): Document? {
            cache[entryName]?.let { return it }
            val entry = archive.getEntry(entryName) ?: return null
            val size = entry.size
            if (size !in 1L..minOf(1_500_000, remaining).toLong()) return null
            remaining -= size.toInt()
            val doc = archive.getInputStream(entry).use { Jsoup.parse(it, null, "") }
            cache[entryName] = doc
            return doc
        }
        val main = document(path) ?: return@use emptyList()
        val base = URI(null, null, "/$path", null)
        main.select("a[href]").asSequence().filter {
            "noteref" in it.attr("epub:type").split(' ') || it.attr("role") == "doc-noteref" ||
                it.selectFirst("sup") != null || it.parent()?.normalName() == "sup"
        }.take(256).mapNotNull { anchor ->
            val resolved = runCatching { base.resolve(anchor.attr("href")).normalize() }.getOrNull() ?: return@mapNotNull null
            if (resolved.isAbsolute || resolved.rawAuthority != null || resolved.rawQuery != null) return@mapNotNull null
            val target = resolved.path.removePrefix("/")
            if (target.split('/').any { it == ".." }) return@mapNotNull null
            val id = resolved.fragment?.takeIf(String::isNotEmpty) ?: return@mapNotNull null
            val node = document(target)?.getElementById(id) ?: return@mapNotNull null
            val body = node.text().ifBlank { node.parent()?.text().orEmpty() }.take(3000)
            val label = anchor.text().trim()
            if (label.isEmpty() || body.isBlank()) return@mapNotNull null
            val paragraph = anchor.parents().firstOrNull { it.normalName() in setOf("p", "li", "blockquote", "div") }
                ?: return@mapNotNull null
            val clone = paragraph.clone()
            val i = paragraph.select("a").indexOf(anchor)
            val copy = clone.select("a").getOrNull(i) ?: return@mapNotNull null
            copy.text("AmuratsuFootnotePosition")
            val parts = clone.text().split("AmuratsuFootnotePosition", limit = 2)
            if (parts.size != 2) return@mapNotNull null
            EpubFootnote(label, parts[0].trimEnd().takeLast(64), parts[1].trimStart().take(64), body)
        }.toList()
    }
}
