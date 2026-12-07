package org.skepsun.kototoro.search.ui.compose

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import org.skepsun.kototoro.R
import org.skepsun.kototoro.core.nav.AppRouter
import org.skepsun.kototoro.search.discovery.DiscoveryFormat
import org.skepsun.kototoro.search.discovery.DiscoveryTitle

@Composable
internal fun isDiscoveryRussian() = LocalConfiguration.current.locales[0].language == "ru"

@Composable
internal fun DiscoveryTitleRow(title: DiscoveryTitle, onClick: () -> Unit) {
    val russian = isDiscoveryRussian()
    Surface(onClick = onClick, color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(16.dp)) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(46.dp, 60.dp).clip(RoundedCornerShape(9.dp))) {
                Image(painterResource(title.format.art), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
                if (!title.cover.isNullOrBlank()) AsyncImage(title.cover, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title.title(russian), style = MaterialTheme.typography.titleMedium, maxLines = 2,
                    overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurface)
                Text(listOf(stringResource(title.format.label), title.credit).filter(String::isNotBlank).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DiscoveryTitleSheet(
    item: DiscoveryTitle, router: AppRouter, onDismiss: () -> Unit,
    onFind: (String, DiscoveryFormat) -> Unit, onShuffle: (() -> Unit)? = null,
) {
    val russian = isDiscoveryRussian()
    val context = LocalContext.current
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 22.dp, end = 22.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(item.format.label), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
            Text(item.title(russian), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            if (item.alternate.isNotBlank() && item.alternate != item.name) Text(if (russian) item.name else item.alternate,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (item.credit.isNotBlank()) Text(item.credit, style = MaterialTheme.typography.bodyMedium)
            item.trackingId?.let { id ->
                OutlinedButton(onClick = {
                    onDismiss()
                    router.openTrackingSiteDetails(org.skepsun.kototoro.scrobbling.common.domain.model.ScrobblerService.SHIKIMORI,
                        id, item.url, popularCatalog = true)
                }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.details)) }
            }
            Button(onClick = { onFind(item.title(russian), item.format) }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.discovery_source_search))
            }
            if (item.title(russian) != item.name) TextButton(onClick = { onFind(item.name, item.format) }) {
                Text(stringResource(R.string.discovery_original))
            }
            val url = item.url?.takeIf { it.startsWith("https://") }
            if (url != null) OutlinedButton(onClick = { router.openExternalBrowser(url) }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(if (item.format == DiscoveryFormat.BOOKS) R.string.discovery_read else R.string.discovery_info))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = {
                    router.shareLink(listOfNotNull(item.title(russian), url).joinToString("\n"), item.title(russian))
                }) { Text(stringResource(R.string.share)) }
                TextButton(onClick = {
                    context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(
                        ClipData.newPlainText(context.getString(R.string.discovery_copy), item.title(russian)),
                    )
                }) { Text(stringResource(R.string.discovery_copy)) }
                if (onShuffle != null) TextButton(onClick = onShuffle) { Text(stringResource(R.string.discovery_another)) }
            }
        }
    }
}
