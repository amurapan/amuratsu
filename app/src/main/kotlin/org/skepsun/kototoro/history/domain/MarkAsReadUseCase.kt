package org.skepsun.kototoro.history.domain

import dagger.Reusable
import org.skepsun.kototoro.core.ui.util.ReversibleHandle
import org.skepsun.kototoro.core.parser.ContentRepository
import org.skepsun.kototoro.history.data.HistoryRepository
import org.skepsun.kototoro.parsers.model.Content
import javax.inject.Inject

@Reusable
class MarkAsReadUseCase @Inject constructor(
    private val historyRepository: HistoryRepository,
    private val mangaRepositoryFactory: ContentRepository.Factory,
) {

    suspend operator fun invoke(manga: Content): ReversibleHandle = invoke(listOf(manga))

    suspend operator fun invoke(manga: Collection<Content>): ReversibleHandle {
        // Resolve remote metadata before opening the single undoable database transaction.
        val positions = manga.distinctBy { it.id }.map { work ->
            val repo = mangaRepositoryFactory.create(work.source)
            val details = if (work.chapters.isNullOrEmpty()) repo.getDetails(work) else work
            val last = requireNotNull(details.chapters?.lastOrNull())
            val page = when (work.source.contentType) {
                org.skepsun.kototoro.parsers.model.ContentType.VIDEO,
                org.skepsun.kototoro.parsers.model.ContentType.NOVEL,
                org.skepsun.kototoro.parsers.model.ContentType.HENTAI_NOVEL -> 0
                else -> repo.getPages(last).lastIndex.coerceAtLeast(0)
            }
            HistoryRepository.FinishedWork(details, last.id, page)
        }
        return historyRepository.markFinished(positions)
    }
}
