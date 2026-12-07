package org.skepsun.kototoro.local.domain

import kotlinx.coroutines.Dispatchers
import org.skepsun.kototoro.core.model.ids
import org.skepsun.kototoro.core.model.isLocal
import org.skepsun.kototoro.core.parser.ContentRepository
import org.skepsun.kototoro.core.util.ext.printStackTraceDebug
import org.skepsun.kototoro.history.data.HistoryRepository
import org.skepsun.kototoro.local.data.LocalMangaRepository
import org.skepsun.kototoro.local.domain.model.LocalContent
import org.skepsun.kototoro.parsers.model.Content
import org.skepsun.kototoro.parsers.model.ContentChapter
import org.skepsun.kototoro.parsers.util.findById
import org.skepsun.kototoro.parsers.util.recoverCatchingCancellable
import org.skepsun.kototoro.parsers.util.runCatchingCancellable
import javax.inject.Inject
import org.skepsun.kototoro.core.db.MangaDatabase
import org.skepsun.kototoro.core.db.entity.toContentChapters

class DeleteReadChaptersUseCase @Inject constructor(
    private val localContentRepository: LocalMangaRepository,
    private val historyRepository: HistoryRepository,
    private val mangaRepositoryFactory: ContentRepository.Factory,
    private val db: MangaDatabase,
) {

    suspend operator fun invoke(manga: Content): Int {
        val localContent = if (manga.isLocal) {
            LocalContent(manga)
        } else {
            checkNotNull(localContentRepository.findSavedContent(manga)) { "Cannot find local manga" }
        }
        val task = getDeletionTask(localContent) ?: return 0
        localContentRepository.deleteChapters(task.manga.manga, task.chaptersIds)
        return task.chaptersIds.size
    }

    internal suspend fun preview(receipts: org.skepsun.kototoro.local.data.DownloadReceipts, only: Content? = null):
        List<Pair<LocalContent, List<org.skepsun.kototoro.local.data.DownloadReceipt>>> = kotlinx.coroutines.withContext(Dispatchers.IO) {
        val works = only?.let(::listOf) ?: localContentRepository.getAll()
        works.mapNotNull { work ->
            val local = if (work.isLocal) LocalContent(work) else localContentRepository.findSavedContent(work)
            local ?: return@mapNotNull null
            val root = local.toUri().toString()
            if (receipts.kept(root)) return@mapNotNull null
            val downloaded = getLocalChapters(local).mapNotNull { receipts.find(root, it.id) }
            if (downloaded.isEmpty()) return@mapNotNull null
            val read = getDeletionTask(local)?.chaptersIds.orEmpty()
            val verified = downloaded.filter { it.chapter in read && runCatching { receipts.unchanged(it) }.getOrDefault(false) }
            if (verified.isEmpty()) null else local to verified
        }
    }

    internal suspend fun clean(receipts: org.skepsun.kototoro.local.data.DownloadReceipts,
        preview: List<Pair<LocalContent, List<org.skepsun.kototoro.local.data.DownloadReceipt>>>): Pair<Int, Long> =
        kotlinx.coroutines.withContext(Dispatchers.IO) {
            var count = 0
            var bytes = 0L
            for ((local, shown) in preview) {
                if (receipts.kept(local.toUri().toString())) continue
                val read = getDeletionTask(local)?.chaptersIds.orEmpty()
                val valid = shown.filter { it.chapter in read && receipts.find(it.root, it.chapter) == it &&
                    runCatching { receipts.unchanged(it) }.getOrDefault(false) }
                if (valid.isEmpty()) continue
                val verified = valid.associateBy { it.chapter }
                localContentRepository.deleteChapters(local.manga, verified.keys) { id, file ->
                    val recorded = verified[id]
                    recorded != null && file.uri.toString() == recorded.uri && !receipts.kept(recorded.root)
                }
                val removed = valid.filter { receipts.file(it.uri)?.exists() == false }.distinctBy { it.uri }
                count += removed.size
                bytes += removed.sumOf { it.bytes }
            }
            count to bytes
        }

    private suspend fun getDeletionTask(manga: LocalContent): DeletionTask? {
        val history = historyRepository.getOne(manga.manga) ?: return null
        val localChapters = getLocalChapters(manga)
        val remoteMangaId = runCatchingCancellable {
            localContentRepository.getRemoteContent(manga.manga)?.id
        }.getOrNull() ?: manga.manga.id
        val dbChapters = runCatchingCancellable {
            db.getChaptersDao().findAll(remoteMangaId).toContentChapters()
        }.getOrDefault(emptyList())
        val combined = (localChapters + dbChapters).distinctBy { it.id }


        val chapters = if (combined.any { it.id == history.chapterId }) {
            combined
        } else {
            getAllChaptersRemote(manga, combined)
        }
        if (chapters.isEmpty()) {
            return null
        }
        val sortedChapters = chapters.sortedBy { it.number }
        val historyChapter = sortedChapters.findById(history.chapterId) ?: return null
        val branch = historyChapter.branch
        val filteredChapters = sortedChapters
            .filter { x -> x.branch == branch }
            .takeWhile { it.id != historyChapter.id }

        val toDeleteIds = filteredChapters.ids().intersect(localChapters.ids())
        return if (toDeleteIds.isEmpty()) {
            null
        } else {
            DeletionTask(
                manga = manga,
                chaptersIds = toDeleteIds,
            )
        }
    }

    private suspend fun getLocalChapters(manga: LocalContent): List<ContentChapter> {
        return manga.manga.chapters.let {
            if (it.isNullOrEmpty()) {
                runCatchingCancellable {
                    localContentRepository.getDetails(manga.manga).chapters
                }.getOrNull()
            } else {
                it
            }
        }.orEmpty()
    }

    private suspend fun getAllChaptersRemote(manga: LocalContent, fallback: List<ContentChapter>): List<ContentChapter> = runCatchingCancellable {
        val remoteContent = checkNotNull(localContentRepository.getRemoteContent(manga.manga))
        checkNotNull(mangaRepositoryFactory.create(remoteContent.source).getDetails(remoteContent).chapters)
    }.getOrDefault(fallback)

    private class DeletionTask(
        val manga: LocalContent,
        val chaptersIds: Set<Long>,
    )
}
