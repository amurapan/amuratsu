package org.skepsun.kototoro.local.ui.info

import android.content.Context
import androidx.core.net.toUri
import androidx.lifecycle.SavedStateHandle
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import org.skepsun.kototoro.core.model.parcelable.ParcelableContent
import org.skepsun.kototoro.core.nav.AppRouter
import org.skepsun.kototoro.core.parser.ContentDataRepository
import org.skepsun.kototoro.core.ui.BaseViewModel
import org.skepsun.kototoro.core.util.ext.MutableEventFlow
import org.skepsun.kototoro.core.util.ext.call
import org.skepsun.kototoro.core.util.ext.toFileOrNull
import org.skepsun.kototoro.local.data.LocalMangaRepository
import org.skepsun.kototoro.local.data.LocalStorageManager
import org.skepsun.kototoro.local.domain.DeleteReadChaptersUseCase
import org.skepsun.kototoro.local.domain.model.LocalContent
import org.skepsun.kototoro.local.domain.model.computeStoredSize
import org.skepsun.kototoro.parsers.model.Content
import javax.inject.Inject

@HiltViewModel
class LocalInfoViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    @ApplicationContext private val context: Context,
    private val contentDataRepository: ContentDataRepository,
    private val localContentRepository: LocalMangaRepository,
    private val storageManager: LocalStorageManager,
    private val receipts: org.skepsun.kototoro.local.data.DownloadReceipts,
    internal val offline: org.skepsun.kototoro.local.data.OfflineCheck,
    private val deleteReadChaptersUseCase: DeleteReadChaptersUseCase,
) : BaseViewModel() {

    private var mangaState: Content? = savedStateHandle.get<ParcelableContent>(AppRouter.KEY_MANGA)?.manga
    private val manga: Content
        get() = checkNotNull(mangaState) {
            "LocalInfoViewModel is not initialized with content"
        }

    val isCleaningUp = MutableStateFlow(false)
    val onCleanedUp = MutableEventFlow<Pair<Int, Long>>()

    val path = MutableStateFlow<String?>(null)
    val size = MutableStateFlow(-1L)
    val availableSize = MutableStateFlow(-1L)

    init {
        launchJob(Dispatchers.Default) {
            val resolved = mangaState?.id
                ?.takeIf { it != 0L }
                ?.let {
                    contentDataRepository.findPreferredLocalContentById(it, withChapters = false)
                        ?: contentDataRepository.findContentById(it, withChapters = false)
                }
                ?: mangaState
            if (resolved != null) {
                mangaState = resolved
                computeSize().join()
            }
        }
    }

    fun initialize(manga: Content) {
        if (mangaState?.id == manga.id && path.value != null) {
            return
        }
        mangaState = manga
        path.value = null
        size.value = -1L
        availableSize.value = -1L
        computeSize()
    }

    internal suspend fun preview() = deleteReadChaptersUseCase.preview(receipts, manga)

    internal fun cleanup(preview: List<Pair<LocalContent, List<org.skepsun.kototoro.local.data.DownloadReceipt>>>) {
        launchJob(Dispatchers.IO) {
            try {
                isCleaningUp.value = true
                onCleanedUp.call(deleteReadChaptersUseCase.clean(receipts, preview))
                computeSize().join()
            } finally { isCleaningUp.value = false }
        }
    }

    private var localRoot: LocalContent? = null
    val kept = MutableStateFlow(false)
    internal fun keep(value: Boolean) {
        val root = localRoot ?: return
        receipts.keep(root.toUri().toString(), value)
        kept.value = value
    }
    internal suspend fun verifyDownloads() = kotlinx.coroutines.withContext(Dispatchers.IO) {
        val root = requireNotNull(localRoot)
        val chapters = localContentRepository.getDetails(root.manga).chapters.orEmpty()
        offline.check(root.toUri().toString(), chapters)
    }

    internal suspend fun repair(check: org.skepsun.kototoro.local.data.CheckedDownload) = kotlinx.coroutines.withContext(Dispatchers.IO) {
        val root = requireNotNull(localRoot)
        val work = requireNotNull(localContentRepository.getRemoteContent(root.manga))
        val chapter = contentDataRepository.findContentById(work.id, withChapters = true)?.chapters.orEmpty()
            .firstOrNull { it.id == check.receipt.chapter } ?: error("Original chapter unavailable")
        offline.repair(chapter, check)
    }

    private fun computeSize() = launchLoadingJob(Dispatchers.Default) {
        val local = localContentRepository.findSavedContent(manga)
        val file = manga.url.toUri().toFileOrNull()
        val resolvedLocal = local ?: file?.let { LocalContent(manga, it) }
        requireNotNull(resolvedLocal)
        localRoot = resolvedLocal
        kept.value = receipts.kept(resolvedLocal.toUri().toString())
        path.value = resolvedLocal.storageUri?.toString() ?: resolvedLocal.file.path
        size.value = resolvedLocal.computeStoredSize(context)
        availableSize.value = storageManager.computeAvailableSize()
    }
}
