package org.skepsun.kototoro.search.ui.compose

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.skepsun.kototoro.R
import org.skepsun.kototoro.home.data.PopularCatalog
import org.skepsun.kototoro.tracking.discovery.domain.TrackingSiteItem

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun QuickSearchDialog(
    onDismiss: () -> Unit,
    onSearch: (SearchNavigationRequest) -> Unit,
    onManageSources: () -> Unit,
    onOpenCatalog: (PopularCatalog) -> Unit,
    onOpenCatalogTitle: (TrackingSiteItem) -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        var showMenu by remember { mutableStateOf(false) }
        Scaffold(
            modifier = Modifier.fillMaxSize().imePadding(),
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.search)) },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.close))
                        }
                    },
                    actions = {
                        Box {
                            IconButton(onClick = { showMenu = true }) {
                                Icon(Icons.Default.MoreVert, stringResource(R.string.more))
                            }
                            DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.extension_management)) },
                                    onClick = {
                                        onDismiss()
                                        onManageSources()
                                    },
                                )
                            }
                        }
                    },
                )
            },
        ) { padding ->
            SearchHomeRoute(
                contentPadding = padding,
                onSearch = { request ->
                    onDismiss()
                    onSearch(request)
                },
                onOpenCatalog = { catalog ->
                    onDismiss()
                    onOpenCatalog(catalog)
                },
                onOpenCatalogTitle = { item ->
                    onDismiss()
                    onOpenCatalogTitle(item)
                },
                focusOnOpen = true,
            )
        }
    }
}
