package org.skepsun.kototoro.search.discovery

import java.text.Normalizer
import java.util.Locale

private val transliteration = listOf(
    "a","b","v","g","d","e","zh","z","i","i","k","l","m","n","o","p","r","s","t","u",
    "f","h","ts","ch","sh","shch","","y","","e","yu","ya",
)

internal fun String.discoveryKey(): String = buildString {
    val folded = Normalizer.normalize(this@discoveryKey.lowercase(Locale.ROOT).replace('ё', 'е'), Normalizer.Form.NFD)
    for (letter in folded) when {
        letter in 'а'..'я' -> append(transliteration[letter - 'а'])
        letter.isLetterOrDigit() -> append(letter)
    }
}

private fun withinOneEdit(left: String, right: String): Boolean {
    if (minOf(left.length, right.length) < 4 || kotlin.math.abs(left.length - right.length) > 1) return false
    val short = if (left.length <= right.length) left else right
    val long = if (left.length <= right.length) right else left
    val first = short.indices.firstOrNull { short[it] != long[it] } ?: return true
    if (short.length == long.length) {
        if (short.regionMatches(first + 1, long, first + 1, short.length - first - 1)) return true
        return first + 1 < short.length && short[first] == long[first + 1] && short[first + 1] == long[first] &&
            short.regionMatches(first + 2, long, first + 2, short.length - first - 2)
    }
    return short.regionMatches(first, long, first + 1, short.length - first)
}

internal fun DiscoveryTitle.searchRank(key: String): Int {
    val names = listOf(name, alternate).filter(String::isNotBlank).map(String::discoveryKey)
    return when {
        key.isEmpty() || key in names -> 0
        names.any { it.startsWith(key) } -> 1
        names.any { key in it } -> 2
        names.any { withinOneEdit(key, it) } -> 3
        key in credit.discoveryKey() -> 4
        else -> 5
    }
}

internal fun DiscoveryTitle.editionGroup(): String {
    if (format == DiscoveryFormat.BOOKS && credit.isNotBlank() &&
        url?.substringBeforeLast('/') == "https://www.gutenberg.org/ebooks") {
        return "gutenberg/${name.discoveryKey()}/${credit.discoveryKey()}"
    }
    return "${format.name}/${url ?: name}"
}
