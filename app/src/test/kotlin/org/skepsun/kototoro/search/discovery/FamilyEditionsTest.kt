package org.skepsun.kototoro.search.discovery

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class FamilyEditionsTest {
    private fun row(name: String, year: Int, relation: String) = RelatedEdition(
        DiscoveryTitle(DiscoveryFormat.ANIME, name, url = name), relation, year.toString(),
    )

    @Test
    fun `story edges order prequels before sequels even if published later`() {
        val debut = row("Debut", 2001, "Prequel")
        val backstory = row("Backstory", 2017, "Prequel")
        val sequel = row("Sequel", 2010, "Sequel")
        val extra = row("Bonus", 2000, "Side story")
        val root = row("Root", 2005, "")
        val family = FamilyEditions(root.title, listOf(sequel, backstory, extra, debut),
            setOf("Backstory" to "Debut", "Debut" to "Root", "Root" to "Sequel"))
        assertEquals(listOf(extra, debut, sequel, backstory), family.ordered(true))
        assertEquals(listOf(backstory, debut, sequel, extra), family.ordered(false))
    }

    @Test
    fun `contradictory source relations terminate without losing works`() {
        val one = row("A", 2008, "Prequel")
        val two = row("B", 2005, "Sequel")
        val data = FamilyEditions(row("Z", 2000, "").title, listOf(one, two), setOf("A" to "B", "B" to "A"))
        assertEquals(setOf(one, two), data.ordered(false).toSet())
    }

    @Test
    fun `book editions share a search row while other authors and films stay separate`() {
        val book = DiscoveryTitle(DiscoveryFormat.BOOKS, "The Time Machine", credit = "H. G. Wells",
            url = "https://www.gutenberg.org/ebooks/35")
        val alternate = book.copy(name = "The time machine", url = "https://www.gutenberg.org/ebooks/99")
        val namesake = alternate.copy(credit = "Another author")
        val movie = book.copy(format = DiscoveryFormat.MOVIES)
        val rows = listOf(book, alternate, namesake, movie).groupBy(DiscoveryTitle::editionGroup)
        assertEquals(3, rows.size)
        assertEquals(listOf(book, alternate), rows.getValue(book.editionGroup()))
    }
}
