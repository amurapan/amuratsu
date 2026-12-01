package org.skepsun.kototoro.core.parser

import org.skepsun.kototoro.core.model.LocalMangaSource
import org.skepsun.kototoro.core.model.LocalNovelSource
import org.skepsun.kototoro.core.model.LocalVideoSource
import org.skepsun.kototoro.core.model.UnknownContentSource
import org.skepsun.kototoro.core.parser.aniliberty.AniLibertyRepository
import org.skepsun.kototoro.core.parser.aniliberty.AniLibertySource
import org.skepsun.kototoro.core.parser.animevost.AnimeVostRepository
import org.skepsun.kototoro.core.parser.animevost.AnimeVostSource
import org.skepsun.kototoro.core.parser.mangadex.MangaDexRepository
import org.skepsun.kototoro.core.parser.mangadex.MangaDexSource
import org.skepsun.kototoro.core.parser.sameband.SameBandRepository
import org.skepsun.kototoro.core.parser.sameband.SameBandSource
import org.skepsun.kototoro.core.parser.starter.StarterCatalog
import org.skepsun.kototoro.core.parser.starter.StarterContentRepository
import org.skepsun.kototoro.core.parser.starter.StarterSource
import org.skepsun.kototoro.local.data.LocalMangaRepository
import org.skepsun.kototoro.local.novel.LocalNovelRepository
import org.skepsun.kototoro.parsers.model.ContentSource
import javax.inject.Inject

internal val builtinCatalogSources: Set<ContentSource> =
    setOf(AniLibertySource, AnimeVostSource, SameBandSource, MangaDexSource)

class BuiltinContentRepositoryProvider @Inject constructor(
    private val localMangaRepository: LocalMangaRepository,
    private val localNovelRepository: LocalNovelRepository,
    private val starterCatalog: StarterCatalog,
    private val aniLibertyRepository: AniLibertyRepository,
    private val animeVostRepository: AnimeVostRepository,
    private val sameBandRepository: SameBandRepository,
    private val mangaDexRepository: MangaDexRepository,
) : ContentRepositoryProvider {

    override fun supports(source: ContentSource): Boolean {
        return source == LocalMangaSource || source == LocalNovelSource ||
            source == LocalVideoSource || source == UnknownContentSource ||
            source in builtinCatalogSources || source is StarterSource
    }

    override fun create(source: ContentSource): ContentRepository? {
        return when (source) {
            LocalMangaSource -> localMangaRepository
            LocalNovelSource -> localNovelRepository
            LocalVideoSource -> localMangaRepository
            UnknownContentSource -> EmptyContentRepository(source)
            AniLibertySource -> aniLibertyRepository
            AnimeVostSource -> animeVostRepository
            SameBandSource -> sameBandRepository
            MangaDexSource -> mangaDexRepository
            is StarterSource -> StarterContentRepository(source, starterCatalog)
            else -> null
        }
    }
}
