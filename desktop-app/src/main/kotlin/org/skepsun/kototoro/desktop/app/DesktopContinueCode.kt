package org.skepsun.kototoro.desktop.app

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import org.skepsun.kototoro.core.source.SourceChapter
import org.skepsun.kototoro.core.source.SourceContent
import org.skepsun.kototoro.core.ui.text.uiString
import java.awt.image.BufferedImage
import java.net.URLEncoder

private fun resumeLink(work: SourceContent, chapter: SourceChapter, position: Int): String {
    val webLink = runCatching { java.net.URI(work.publicUrl) }.getOrNull()
    val publicLink = webLink?.takeIf { it.scheme == "https" && it.host != null && it.userInfo == null &&
        it.rawQuery == null && it.rawFragment == null }?.toASCIIString().orEmpty()
    val fields = mapOf("work" to publicLink, "title" to work.title.take(180), "source" to work.source.name,
        "id" to work.id.toString(), "chapter" to chapter.id.toString(), "number" to chapter.number.toString(),
        "volume" to chapter.volume.toString(), "position" to position.coerceAtLeast(0).toString())
    return "amuratsu://continue/open?" + fields.entries.joinToString("&") { (key, value) -> "$key=${URLEncoder.encode(value, Charsets.UTF_8)}" }
}

@Composable
internal fun DesktopContinueCode(work: SourceContent, chapter: SourceChapter, position: Int, close: () -> Unit) {
    val url = remember(work.id, chapter.id, position) { resumeLink(work, chapter, position) }
    val image = remember(url) {
        runCatching {
            require(url.toByteArray().size <= 1500)
            val bits = QRCodeWriter().encode(url, BarcodeFormat.QR_CODE, 400, 400)
            val pixels = IntArray(400 * 400) { if (bits[it % 400, it / 400]) -0x1000000 else -1 }
            BufferedImage(400, 400, BufferedImage.TYPE_INT_RGB).apply { setRGB(0, 0, 400, 400, pixels, 0, 400) }.toComposeImageBitmap()
        }.getOrNull()
    }
    AlertDialog(onDismissRequest = close, title = { Text(uiString("continue_phone")) },
        text = { if (image == null) Text(uiString("continue_unavailable")) else Image(image, work.title, Modifier.size(290.dp)) },
        confirmButton = { TextButton(close) { Text(uiString("close")) } })
}
