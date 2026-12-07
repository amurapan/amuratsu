package org.skepsun.kototoro.local.data

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import org.skepsun.kototoro.core.network.ContentHttpClient
import org.skepsun.kototoro.core.parser.ContentRepository
import org.skepsun.kototoro.parsers.model.ContentChapter
import org.skepsun.kototoro.parsers.util.await
import org.skepsun.kototoro.parsers.util.runCatchingCancellable

internal data class CheckedDownload(val receipt: DownloadReceipt, val broken: List<DownloadEntry>, val okay: Boolean)

class OfflineCheck @Inject constructor(
    private val receipts: DownloadReceipts,
    private val repositories: ContentRepository.Factory,
    @ContentHttpClient private val network: OkHttpClient,
    @ApplicationContext private val context: Context,
) {
    internal suspend fun check(root: String, chapters: List<ContentChapter>) = withContext(Dispatchers.IO) {
        chapters.mapNotNull { chapter ->
            val receipt = receipts.find(root, chapter.id) ?: return@mapNotNull null
            if (receipt.entries.isEmpty()) {
                CheckedDownload(receipt, emptyList(), runCatchingCancellable { receipts.unchanged(receipt) }.getOrDefault(false))
            } else {
                val broken = receipts.damaged(receipt)
                CheckedDownload(receipt, broken, broken.isEmpty())
            }
        }
    }

    internal fun page(entry: DownloadEntry): Int? =
        entry.name.substringBeforeLast('.').takeLast(4).toIntOrNull()
            ?.takeIf { entry.name.substringAfterLast('.').lowercase() in setOf("jpeg", "jpg", "png", "webp", "gif", "avif", "jxl", "bmp") }

    internal fun canRepair(check: CheckedDownload): Boolean =
        check.broken.isNotEmpty() && check.broken.all { page(it) != null } &&
            receipts.file(check.receipt.uri)?.filePath?.let { File(it).parentFile?.canWrite() } == true

    internal suspend fun repair(chapter: ContentChapter, check: CheckedDownload) = withContext(Dispatchers.IO) {
        require(canRepair(check))
        val receipt = check.receipt
        val uri = requireNotNull(receipts.file(receipt.uri))
        val archive = File(requireNotNull(uri.filePath))
        val stamp = archive.lastModified() to archive.length()
        val repo = repositories.create(chapter.source)
        val pages = repo.getPages(chapter)
        val temporary = Files.createTempDirectory(context.cacheDir.toPath(), "offline-repair-").toFile()
        val replacement = File.createTempFile(".amuratsu-repair-", ".tmp", archive.parentFile)
        try {
            val repairs = check.broken.associate { entry ->
                val index = requireNotNull(page(entry))
                val source = pages[index]
                val request = repo.createPageRequest(repo.getPageUrl(source), source)
                val downloaded = File(temporary, index.toString())
                network.newCall(request).await().use { response ->
                    check(response.isSuccessful)
                    response.body.byteStream().use { input -> downloaded.outputStream().use { output ->
                        val buffer = ByteArray(65536)
                        var total = 0L
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            total += count
                            require(total <= entry.size)
                            output.write(buffer, 0, count)
                        }
                    } }
                }
                check(downloaded.inputStream().use { receipts.matches(it, entry) })
                entry.name to downloaded
            }
            val existing = if (repairs.size < receipt.entries.size) ZipFile(archive) else null
            try {
                ZipOutputStream(replacement.outputStream().buffered()).use { output ->
                    for (entry in receipt.entries) {
                        val repaired = repairs[entry.name]
                        val input = repaired?.inputStream() ?: requireNotNull(existing).getInputStream(existing.getEntry(entry.name))
                        output.putNextEntry(ZipEntry(entry.name))
                        input.use { it.copyTo(output) }
                        output.closeEntry()
                    }
                }
            } finally { existing?.close() }
            ZipFile(replacement).use { zip ->
                for (entry in receipt.entries) check(zip.getInputStream(zip.getEntry(entry.name)).use { receipts.matches(it, entry) })
            }
            check(receipts.find(receipt.root, receipt.chapter) == receipt && stamp == (archive.lastModified() to archive.length()))
            Files.move(replacement.toPath(), archive.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            receipts.record(receipt.root, receipt.chapter, uri, archive)
        } finally {
            temporary.deleteRecursively()
            replacement.delete()
        }
    }
}
