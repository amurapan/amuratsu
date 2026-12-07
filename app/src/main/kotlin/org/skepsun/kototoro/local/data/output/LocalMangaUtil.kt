package org.skepsun.kototoro.local.data.output

import com.hippo.unifile.UniFile
import org.skepsun.kototoro.parsers.model.Content
import java.io.File

class LocalContentUtil(
    private val manga: Content,
    private val file: UniFile,
    private val cacheDir: File,
) {

    suspend fun deleteChapters(ids: Set<Long>, canRemove: ((Long, UniFile) -> Boolean)? = null) {
        if (file.isDirectory) {
            LocalContentDirOutput(file, manga, cacheDir).use { output ->
                try {
                    output.deleteChapters(ids, canRemove)
                } finally {
                    // Persist the chapters that were removed even when another one failed,
                    // otherwise the index keeps pointing at files that are already gone.
                    output.finish()
                }
            }
        } else if (canRemove == null) {
            LocalContentZipOutput.filterChapters(file, manga, ids, cacheDir)
        }
    }
}
