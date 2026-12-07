package org.skepsun.kototoro.search.discovery

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.skepsun.kototoro.home.data.catalogLibraryOrigin
import org.skepsun.kototoro.video.ui.isMarkedExtra

class DiscoveryIdentityTest {
    @Test
    fun `shelf ids survive translation and separate adaptations`() {
        val book = DiscoveryTitle(DiscoveryFormat.BOOKS, "Dune", url = "https://example.org/book/2")
        assertEquals(book.libraryContent().id, book.copy(name = "Дюна").libraryContent().id)
        assertNotEquals(book.libraryContent().id, book.copy(format = DiscoveryFormat.MOVIES).libraryContent().id)
        assertEquals(DiscoveryFormat.BOOKS, book.libraryContent().discoveryTitle()?.format)
    }

    @Test
    fun `catalog entry reuses native library id`() {
        val manga = DiscoveryTitle(DiscoveryFormat.MANGA, "One Piece", url = "https://shikimori.io/mangas/13-one-piece", trackingId = 13)
        assertEquals(13L, catalogLibraryOrigin(manga.libraryContent().id)?.remoteId)
    }

    @Test
    fun `exact and transliterated results rank ahead of typos and unrelated names`() {
        val anime = DiscoveryTitle(DiscoveryFormat.ANIME, "Naruto", "Наруто")
        assertEquals(0, anime.searchRank("Наруто".discoveryKey()))
        assertEquals(3, anime.searchRank("Нарутто".discoveryKey()))
        assertEquals(3, anime.searchRank("Naurto".discoveryKey()))
        assertEquals(5, anime.searchRank("Nautilus".discoveryKey()))
        assertTrue(isMarkedExtra("OVA 2"))
        assertTrue(isMarkedExtra("Сезон 1 — трейлер"))
        assertFalse(isMarkedExtra("Supernova"))
    }
}
