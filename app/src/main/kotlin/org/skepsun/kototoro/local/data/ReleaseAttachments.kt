package org.skepsun.kototoro.local.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.zip.ZipFile
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.skepsun.kototoro.local.epub.EpubContentCache
import org.skepsun.kototoro.local.epub.EpubReaderImpl
import org.skepsun.kototoro.parsers.model.ContentType

@Singleton
class ReleaseAttachments @Inject constructor(@ApplicationContext private val context: Context) {
    private val registry = context.getSharedPreferences("release_attachments", Context.MODE_PRIVATE)
    private val copies = File(context.filesDir, "release_attachments")
    private fun key(work: Long, chapter: Long) = "$work/$chapter"
    fun uri(work: Long, chapter: Long): Uri? = registry.getString(key(work, chapter), null)?.let(Uri::parse)

    suspend fun attach(work: Long, chapter: Long, type: ContentType?, selected: Uri) = withContext(Dispatchers.IO) {
        require(selected.scheme == "content")
        val resolver = context.contentResolver
        if (type == ContentType.VIDEO || type == ContentType.HENTAI_VIDEO) {
            resolver.openAssetFileDescriptor(selected, "r")?.use { check(it.length != 0L) } ?: error("Unreadable file")
            resolver.takePersistableUriPermission(selected, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            replace(work, chapter, selected)
        } else {
            val novel = type == ContentType.NOVEL || type == ContentType.HENTAI_NOVEL
            copies.mkdirs()
            val temp = File.createTempFile("attached-", ".tmp", copies)
            val target = File(copies, "${java.util.UUID.randomUUID()}." + if (novel) "epub" else "cbz")
            try {
                requireNotNull(resolver.openInputStream(selected)).use { input -> temp.outputStream().use { input.copyTo(it) } }
                ZipFile(temp).use { zip ->
                    if (novel) require(zip.getEntry("META-INF/container.xml") != null)
                    else require(zip.entries().asSequence().any { !it.isDirectory &&
                        it.name.substringAfterLast('.').lowercase() in setOf("jpg","jpeg","webp","png","gif","avif") })
                }
                Files.move(temp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
                try { replace(work, chapter, Uri.fromFile(target)) } catch (e: Exception) { target.delete(); throw e }
            } finally { temp.delete() }
        }
    }

    suspend fun novelText(work: Long, chapter: Long): String? = withContext(Dispatchers.IO) {
        val value = uri(work, chapter) ?: return@withContext null
        if (value.scheme != "file") return@withContext null
        val file = File(requireNotNull(value.path))
        if (file.extension != "epub") return@withContext null
        val book = EpubReaderImpl(EpubContentCache.getInstance()).readEpub(file) ?: error("Cannot open EPUB")
        book.chapters.joinToString("\n\n") { listOf(it.title, it.content).filter(String::isNotBlank).joinToString("\n\n") }
    }
    @Synchronized
    private fun replace(work: Long, chapter: Long, next: Uri?) {
        val previous = uri(work, chapter)
        if (previous == next) return
        check(registry.edit().putString(key(work, chapter), next?.toString()).commit()) { "Failed to save attachment" }
        if (previous?.scheme == "file") previous.path?.let(::File)?.takeIf { it.parentFile == copies }?.delete()
    }

    fun detach(work: Long, chapter: Long) = replace(work, chapter, null)
}
