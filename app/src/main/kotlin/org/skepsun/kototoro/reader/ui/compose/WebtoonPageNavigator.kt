package org.skepsun.kototoro.reader.ui.compose

import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil3.ImageLoader
import coil3.compose.AsyncImage
import org.skepsun.kototoro.R
import org.skepsun.kototoro.reader.ui.pager.ReaderPage

@Composable
internal fun WebtoonPageNavigator(
    pages: List<ReaderPage>, visible: IntRange, pipeline: ComposeReaderImagePipeline, images: ImageLoader,
    modifier: Modifier, jump: (Int) -> Unit,
) {
    val seen = remember { mutableStateMapOf<Long, Boolean>() }
    val active = pages.getOrNull(visible.first) ?: return
    LaunchedEffect(visible, pages) {
        for (index in visible) pages.getOrNull(index)?.let { seen[it.readerKey] = true }
    }
    var expanded by remember(active.chapterId) { mutableStateOf(false) }
    val choices = remember(pages, active.chapterId, seen.size) {
        pages.withIndex().filter { it.value.chapterId == active.chapterId && it.value.readerKey in seen }
    }
    if (choices.size < 2) return
    Column(modifier, horizontalAlignment = Alignment.End) {
        FilledTonalIconButton({ expanded = !expanded }, modifier = Modifier.size(48.dp).pointerInput(active.chapterId) {
            detectVerticalDragGestures(onDragStart = { expanded = true }) { change, _ -> change.consume() }
        }) { Text((active.index + 1).toString(), modifier = Modifier, style = MaterialTheme.typography.labelMedium) }
        if (expanded) Surface(shape = MaterialTheme.shapes.medium, tonalElevation = 4.dp) {
            LazyRow(Modifier.widthIn(max = 288.dp), contentPadding = PaddingValues(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                items(choices, key = { it.value.readerKey }) { (position, page) ->
                    Surface({ jump(position); expanded = false }, shape = MaterialTheme.shapes.small) {
                        Box(Modifier.size(55.dp, 80.dp)) {
                            val model = when (val asset = pipeline.cachedState(page.readerKey)) {
                                is ComposeReaderImageState.OriginalReady -> asset.original
                                is ComposeReaderImageState.Enhancing -> asset.original
                                is ComposeReaderImageState.EnhancedReady -> asset.original
                                else -> null
                            }
                            if (model != null) AsyncImage(model, stringResource(R.string.webtoon_jump_page, page.index + 1),
                                imageLoader = images, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                            Surface(Modifier.align(Alignment.BottomCenter), color = MaterialTheme.colorScheme.surface) {
                                Text((page.index + 1).toString(), Modifier.padding(horizontal = 4.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
