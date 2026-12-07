package org.skepsun.kototoro.favourites.domain.library

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.skepsun.kototoro.core.db.MangaDatabase
import org.skepsun.kototoro.core.db.dao.MangaDao

class FavouriteContentResolverTest {
    @Test
    fun `catalog and parser ids of either sign reach storage`() = runTest {
        val database = mockk<MangaDatabase>()
        val dao = mockk<MangaDao>()
        every { database.getMangaDao() } returns dao
        val keys = listOf(-183L, Long.MIN_VALUE, 59L)
        coEvery { dao.findWithTagsByIds(keys) } returns emptyList()

        val results = FavouriteContentResolver(database).resolveByDisplayMangaIds(keys + keys.first())
        assertTrue(results.isEmpty())
        coVerify(exactly = 1) { dao.findWithTagsByIds(keys) }
    }
}
