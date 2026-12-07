package org.skepsun.kototoro.search.discovery

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.jsoup.Jsoup

internal data class FanfictionFilter(
    val fandom: String, val pairing: String, val exclude: String, val language: String, val words: String, val complete: Boolean,
) {
    fun url() = "https://archiveofourown.org/works/search".toHttpUrl().newBuilder().apply {
        fun field(key: String, value: String) { if (value.isNotBlank()) addQueryParameter("work_search[$key]", value.trim()) }
        field("fandom_names", fandom)
        field("relationship_names", pairing)
        field("language_id", language)
        field("word_count", words)
        if (complete) field("complete", "T")
        field("query", exclude.split(',').map(String::trim).filter(String::isNotBlank)
            .joinToString(" ") { "-\"${it.replace("\"", "")}\"" })
    }.build()
}

internal fun parseFanfictionPage(html: String): List<DiscoveryTitle> {
    val doc = Jsoup.parse(html, "https://archiveofourown.org/")
    val rows = doc.select("li.work.blurb")
    if (rows.isEmpty() && doc.selectFirst("#main.works-search, #main.works-index, #main .works-search, .works-search, form#new_work_search, ol.work.index") == null)
        throw java.io.IOException("Unrecognized archive response")
    return rows.mapNotNull { row ->
        val entry = row.selectFirst("h4.heading a[href^=/works/]") ?: return@mapNotNull null
        val words = row.selectFirst("dd.words")?.text()?.replace(",", "")?.toIntOrNull()
        val language = row.selectFirst("dd.language")?.attr("lang").orEmpty()
        DiscoveryTitle(DiscoveryFormat.BOOKS, entry.text(), credit = listOfNotNull(
            row.selectFirst("a[rel=author]")?.text(), row.selectFirst("dd.language")?.text(), row.selectFirst("dd.chapters")?.text(),
        ).joinToString(" · "), url = entry.absUrl("href"), genres = row.select("li.freeforms a.tag").eachText(),
            words = words, textLanguages = listOf(language).filter(String::isNotBlank))
    }
}
