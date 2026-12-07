package org.skepsun.kototoro.favourites.ui.compose

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.skepsun.kototoro.R
import org.skepsun.kototoro.core.ui.search.DiscoveryArtCard

@Composable
internal fun EmptyCollectionScreen(contentPadding: PaddingValues, onBrowse: () -> Unit, onImport: () -> Unit, onShelf: () -> Unit) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Box(Modifier.padding(contentPadding), contentAlignment = Alignment.Center) {
            Column(Modifier.widthIn(max = 520.dp).verticalScroll(rememberScrollState()).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                DiscoveryArtCard(stringResource(R.string.discovery_library_title), onBrowse,
                    Modifier.fillMaxWidth().height(156.dp)) {
                    coil3.compose.AsyncImage(R.drawable.discover_books, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
                }
                Text(stringResource(R.string.discovery_library_body), style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onBrowse) { Text(stringResource(R.string.discovery_library_action)) }
                    TextButton(onClick = onImport) { Text(stringResource(R.string.import_file)) }
                }
                TextButton(onClick = onShelf) { Text(stringResource(R.string.shelf_import)) }
            }
        }
    }
}
