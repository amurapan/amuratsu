package org.skepsun.kototoro.local.data

import android.content.Context
import android.net.Uri
import com.hippo.unifile.UniFile
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.util.zip.CRC32
import java.util.zip.ZipFile
import javax.inject.Inject
import javax.inject.Singleton
import org.json.JSONArray
import org.json.JSONObject

internal data class DownloadEntry(val name: String, val size: Long, val crc: Long)
internal data class DownloadReceipt(
    val root: String, val chapter: Long, val uri: String, val bytes: Long,
    val digest: String, val entries: List<DownloadEntry>,
)

@Singleton
class DownloadReceipts @Inject constructor(@ApplicationContext private val context: Context) {
    private val store = context.getSharedPreferences("amuratsu_download_receipts", Context.MODE_PRIVATE)
    private fun key(root: String, chapter: Long) = "$root|$chapter"
    internal fun kept(root: String) = store.getBoolean("keep/$root", false)
    internal fun keep(root: String, keep: Boolean) = store.edit().putBoolean("keep/$root", keep).apply()
    internal fun file(uri: String): UniFile? = UniFile.fromUri(context, Uri.parse(uri))
    private fun InputStream.digest(): String {
        val md = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(65536)
        while (true) {
            val count = read(buffer)
            if (count < 0) break
            md.update(buffer, 0, count)
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    internal fun record(root: String, chapter: Long, target: UniFile, original: File) {
        val entries = JSONArray()
        if (target.name.orEmpty().endsWith(".cbz", true)) {
            ZipFile(original).use { zip ->
                for (entry in zip.entries()) if (!entry.isDirectory) {
                    entries.put(JSONArray().put(entry.name).put(entry.size).put(entry.crc))
                }
            }
        }
        val receipt = JSONObject().put("uri", target.uri.toString()).put("bytes", original.length())
            .put("sha256", original.inputStream().use { it.digest() }).put("entries", entries)
        store.edit().putString(key(root, chapter), receipt.toString()).apply()
    }

    internal fun find(root: String, chapter: Long): DownloadReceipt? {
        val raw = store.getString(key(root, chapter), null) ?: return null
        return runCatching {
            val json = JSONObject(raw)
            val array = json.getJSONArray("entries")
            val entries = List(array.length()) { index ->
                val row = array.getJSONArray(index)
                DownloadEntry(row.getString(0), row.getLong(1), row.getLong(2))
            }
            DownloadReceipt(root, chapter, json.getString("uri"), json.getLong("bytes"), json.getString("sha256"), entries)
        }.getOrNull()
    }

    internal fun unchanged(receipt: DownloadReceipt): Boolean {
        val target = file(receipt.uri) ?: return false
        return target.exists() && target.length() == receipt.bytes &&
            target.openInputStream().use { it.digest() } == receipt.digest
    }

    internal fun damaged(receipt: DownloadReceipt): List<DownloadEntry> {
        val target = file(receipt.uri) ?: return receipt.entries
        val source = target.filePath?.let(::File)?.takeIf(File::isFile)
        val temporary = if (source == null) File.createTempFile("check-download-", ".cbz", context.cacheDir) else null
        return try {
            if (temporary != null) target.openInputStream().use { input -> temporary.outputStream().use { input.copyTo(it) } }
            ZipFile(source ?: requireNotNull(temporary)).use { zip ->
                receipt.entries.filter { entry ->
                    val archived = zip.getEntry(entry.name)
                    archived == null || archived.size != entry.size || archived.crc != entry.crc ||
                        !runCatching { zip.getInputStream(archived).use { matches(it, entry) } }.getOrDefault(false)
                }
            }
        } catch (_: java.io.IOException) {
            receipt.entries
        } finally { temporary?.delete() }
    }

    internal fun matches(stream: InputStream, expected: DownloadEntry): Boolean {
        val crc = CRC32()
        val buffer = ByteArray(65536)
        var size = 0L
        while (true) {
            val count = stream.read(buffer)
            if (count < 0) break
            size += count
            if (size > expected.size) return false
            crc.update(buffer, 0, count)
        }
        return size == expected.size && crc.value == expected.crc
    }
}
