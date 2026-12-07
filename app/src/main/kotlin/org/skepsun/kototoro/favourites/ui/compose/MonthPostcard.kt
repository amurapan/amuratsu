package org.skepsun.kototoro.favourites.ui.compose

import android.content.Context
import android.graphics.*
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil3.ImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.skepsun.kototoro.R
import org.skepsun.kototoro.favourites.domain.library.FavouriteCardRow
import org.skepsun.kototoro.parsers.util.runCatchingCancellable
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private suspend fun renderPostcard(
    context: Context, loader: ImageLoader, month: String, titles: List<FavouriteCardRow>, count: String?,
): Bitmap {
    val bitmap = Bitmap.createBitmap(960, 1200, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val pen = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    canvas.drawColor(Color.rgb(43, 31, 41))
    fun text(value: String, x: Float, y: Float, size: Float, width: Float) {
        pen.color = Color.WHITE
        pen.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        pen.textSize = size
        val end = pen.breakText(value, true, width, null)
        canvas.drawText(if (end == value.length) value else value.take((end - 1).coerceAtLeast(0)) + "…", x, y, pen)
    }
    text("Amuratsu", 48f, 70f, 28f, 860f)
    text(month, 48f, 142f, 54f, 860f)
    val cols = if (titles.size == 1) 1 else if (titles.size <= 4) 2 else 3
    val width = (864f - (cols - 1) * 16f) / cols
    val height = minOf(880f / ((titles.size + cols - 1) / cols), width * 1.52f)
    titles.forEachIndexed { i, work ->
        val x = 48 + i % cols * (width + 16)
        val y = 195 + i / cols * (height + 15)
        val area = RectF(x, y, x + width, y + height - 48)
        pen.color = Color.rgb(88, 59, 75)
        canvas.drawRoundRect(area, 12f, 12f, pen)
        val url = work.resolvedCoverUrl
        if (url != null) {
            val result = loader.execute(ImageRequest.Builder(context).data(url).size(720).allowHardware(false).build())
            (result as? SuccessResult)?.image?.toBitmap()?.let { cover ->
                val scale = maxOf(area.width() / cover.width, area.height() / cover.height)
                val w = (area.width() / scale).toInt().coerceIn(1, cover.width)
                val h = (area.height() / scale).toInt().coerceIn(1, cover.height)
                val l = (cover.width - w) / 2
                val t = (cover.height - h) / 2
                canvas.drawBitmap(cover, Rect(l, t, l + w, t + h), area, null)
            }
        }
        text(work.resolvedTitle, x, area.bottom + 34, 24f, width)
    }
    count?.let { text(it, 48f, 1150f, 29f, 860f) }
    return bitmap
}

@Composable
internal fun MonthPostcardDialog(rows: List<FavouriteCardRow>, loader: ImageLoader, close: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var month by remember { mutableStateOf(YearMonth.now()) }
    val title = month.format(DateTimeFormatter.ofPattern("LLLL yyyy"))
    val records by produceState<Set<Long>>(emptySet(), month) {
        val zone = ZoneId.systemDefault()
        val begin = month.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val end = month.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
        value = withContext(Dispatchers.IO) {
            val database = dagger.hilt.android.EntryPointAccessors.fromApplication(
                context.applicationContext, org.skepsun.kototoro.core.BaseApp.BaseAppEntryPoint::class.java,
            ).database().get()
            database.getReadingRecordDao().findOverlapping(begin, end).mapTo(mutableSetOf()) { it.mangaId }
        }
    }
    val available = remember(month, records, rows) { rows.filter { row ->
        row.entityId in records || row.lastReadAt?.let {
            YearMonth.from(Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault())) == month
        } == true
    } }
    var picks by remember(available) { mutableStateOf(available.take(4).map { it.entityId }) }
    var favourite by remember(available) { mutableStateOf<Long?>(null) }
    var numbers by remember { mutableStateOf(false) }
    var writing by remember { mutableStateOf(false) }
    val count = stringResource(R.string.card_work_count, picks.size)
    val write = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
        if (uri != null) scope.launch {
            writing = true
            val works = available.filter { it.entityId in picks }.sortedByDescending { it.entityId == favourite }
            runCatchingCancellable { withContext(Dispatchers.IO) {
                val card = renderPostcard(context, loader, title, works, count.takeIf { numbers })
                try { requireNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { require(card.compress(Bitmap.CompressFormat.PNG, 100, it)) } }
                finally { card.recycle() }
            } }.onSuccess { close() }.onFailure { Toast.makeText(context, R.string.shelf_file_error, Toast.LENGTH_LONG).show() }
            writing = false
        }
    }
    AlertDialog(onDismissRequest = { if (!writing) close() }, title = { Text(stringResource(R.string.month_card)) },
        text = { Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton({ month = month.minusMonths(1) }) { Text("‹") }
                Text(title, Modifier.weight(1f))
                TextButton({ month = month.plusMonths(1) }, enabled = month < YearMonth.now()) { Text("›") }
            }
            if (available.isEmpty()) Text(stringResource(R.string.month_card_empty))
            LazyColumn(Modifier.heightIn(max = 320.dp)) {
                items(available, key = { it.entityId }) { work ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(work.entityId in picks, { checked ->
                            if (!checked) picks = picks - work.entityId else if (picks.size < 6) picks = picks + work.entityId
                        }, enabled = picks.size < 6 || work.entityId in picks)
                        Text(work.resolvedTitle, Modifier.weight(1f))
                        if (work.entityId in picks) TextButton({ favourite = work.entityId }) { Text(if (favourite == work.entityId) "★" else "☆") }
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(numbers, { numbers = it }); Text(stringResource(R.string.card_show_count)) }
            if (writing) LinearProgressIndicator(Modifier.fillMaxWidth())
        } }, confirmButton = { TextButton({ write.launch("Amuratsu-$month.png") }, enabled = picks.isNotEmpty() && !writing) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(close, enabled = !writing) { Text(stringResource(R.string.cancel)) } })
}
