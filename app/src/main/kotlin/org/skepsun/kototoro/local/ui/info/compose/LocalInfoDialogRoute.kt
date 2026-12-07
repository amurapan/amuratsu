package org.skepsun.kototoro.local.ui.info.compose

import android.widget.Toast
import androidx.compose.runtime.*
import kotlinx.coroutines.launch
import org.skepsun.kototoro.parsers.util.runCatchingCancellable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.skepsun.kototoro.R
import org.skepsun.kototoro.core.ui.adaptive.TvTextButton
import org.skepsun.kototoro.core.ui.adaptive.tvChipRing
import org.skepsun.kototoro.core.ui.compose.KototoroLinearProgressIndicator
import org.skepsun.kototoro.core.ui.progress.CircularProgressIndicator
import org.skepsun.kototoro.core.util.FileSize
import org.skepsun.kototoro.core.util.ext.getQuantityStringSafe
import org.skepsun.kototoro.local.ui.info.LocalInfoViewModel
import org.skepsun.kototoro.parsers.model.Content

@Composable
fun LocalInfoDialogRoute(
    manga: Content,
    onDismissRequest: () -> Unit,
    viewModel: LocalInfoViewModel = hiltViewModel(key = "local-info-${manga.id}"),
) {
    val context = LocalContext.current

    LaunchedEffect(manga) {
        viewModel.initialize(manga)
    }

    LaunchedEffect(viewModel.onCleanedUp) {
        viewModel.onCleanedUp.collect { event ->
            event?.consume { result ->
                val text = if (result.first == 0 && result.second == 0L) {
                    context.getString(R.string.no_chapters_deleted)
                } else {
                    context.getString(
                        R.string.chapters_deleted_pattern,
                        context.resources.getQuantityStringSafe(R.plurals.chapters, result.first, result.first),
                        FileSize.BYTES.format(context, result.second),
                    )
                }
                Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
            }
        }
    }

    val path by viewModel.path.collectAsStateWithLifecycle()
    val size by viewModel.size.collectAsStateWithLifecycle()
    val availableSize by viewModel.availableSize.collectAsStateWithLifecycle()
    val isCleaningUp by viewModel.isCleaningUp.collectAsStateWithLifecycle()

    val scope = rememberCoroutineScope()
    val kept by viewModel.kept.collectAsStateWithLifecycle()
    var checking by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf<List<org.skepsun.kototoro.local.data.CheckedDownload>?>(null) }
    var preview by remember { mutableStateOf<List<Pair<org.skepsun.kototoro.local.domain.model.LocalContent,
        List<org.skepsun.kototoro.local.data.DownloadReceipt>>>?>(null) }
    fun runCheck(action: suspend () -> Unit) {
        if (checking) return
        checking = true
        scope.launch {
            try {
                runCatchingCancellable { action() }.onFailure { Toast.makeText(context, R.string.error, Toast.LENGTH_SHORT).show() }
            } finally { checking = false }
        }
    }
    preview?.let { selection ->
        val files = selection.flatMap { it.second }.distinctBy { it.uri }
        AlertDialog(onDismissRequest = { preview = null }, title = { Text(stringResource(R.string.delete_read_chapters)) },
            text = { Text(if (files.isEmpty()) stringResource(R.string.no_chapters_deleted) else stringResource(
                R.string.offline_cleanup_preview, files.size, FileSize.BYTES.format(context, files.sumOf { it.bytes }))) },
            confirmButton = { if (files.isNotEmpty()) TvTextButton({ viewModel.cleanup(selection); preview = null }) { Text(stringResource(R.string.delete)) } },
            dismissButton = { TvTextButton({ preview = null }) { Text(stringResource(R.string.close)) } })
        return
    }
    results?.let { verified ->
        AlertDialog(onDismissRequest = { if (!checking) results = null }, title = { Text(stringResource(R.string.offline_verify)) },
            text = { androidx.compose.foundation.lazy.LazyColumn {
                item { Text(if (verified.isEmpty()) stringResource(R.string.offline_unknown) else stringResource(R.string.offline_ok, verified.count { it.okay })) }
                verified.filterNot { it.okay }.forEach { result ->
                    item { Text(stringResource(R.string.offline_failed_file, android.net.Uri.parse(result.receipt.uri).lastPathSegment.orEmpty())) }
                    items(result.broken.size) { index ->
                        val entry = result.broken[index]
                        Text(viewModel.offline.page(entry)?.let { stringResource(R.string.offline_page_damage, it + 1, entry.name) } ?: entry.name)
                    }
                    if (viewModel.offline.canRepair(result)) item {
                        TvTextButton({ runCheck { viewModel.repair(result); results = viewModel.verifyDownloads() } }, enabled = !checking) {
                            Text(stringResource(R.string.offline_repair_pages, result.broken.size))
                        }
                    }
                }
            } }, confirmButton = { TvTextButton({ results = null }, enabled = !checking) { Text(stringResource(R.string.close)) } })
        return
    }

    LocalInfoDialog(
        path = path,
        size = size,
        availableSize = availableSize,
        isCleaningUp = isCleaningUp || checking,
        kept = kept,
        onKeep = { viewModel.keep(!kept) },
        onVerify = { runCheck { results = viewModel.verifyDownloads() } },
        onCleanupClick = { runCheck { preview = viewModel.preview() } },
        onDismissRequest = onDismissRequest,
    )
}

@Composable
private fun LocalInfoDialog(
    path: String?,
    size: Long,
    availableSize: Long,
    isCleaningUp: Boolean,
    kept: Boolean,
    onKeep: () -> Unit,
    onVerify: () -> Unit,
    onCleanupClick: () -> Unit,
    onDismissRequest: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = {
            if (!isCleaningUp) {
                onDismissRequest()
            }
        },
        title = {
            Text(text = stringResource(R.string.saved_manga))
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.location),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = path.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
                StorageUsageBar(size = size, availableSize = availableSize)
                StorageUsageLabel(
                    color = MaterialTheme.colorScheme.primary,
                    text = if (size >= 0L) {
                        stringResource(
                            R.string.memory_usage_pattern,
                            stringResource(R.string.this_manga),
                            FileSize.BYTES.format(LocalContext.current, size),
                        )
                    } else {
                        stringResource(R.string.this_manga)
                    },
                )
                StorageUsageLabel(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    text = if (availableSize >= 0L) {
                        stringResource(
                            R.string.memory_usage_pattern,
                            stringResource(R.string.available),
                            FileSize.BYTES.format(LocalContext.current, availableSize),
                        )
                    } else {
                        stringResource(R.string.available)
                    },
                )
                androidx.compose.material3.FilterChip(kept, onKeep, { Text(stringResource(R.string.offline_keep)) }, enabled = path != null && !isCleaningUp)
                AssistChip(onClick = onVerify, label = { Text(stringResource(R.string.offline_verify)) }, enabled = path != null && !isCleaningUp)
                AssistChip(
                    enabled = !isCleaningUp,
                    onClick = onCleanupClick,
                    leadingIcon = {
                        if (isCleaningUp) {
                            CircularProgressIndicator(
                                modifier = Modifier.height(18.dp),
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Icon(
                                painter = painterResource(R.drawable.ic_delete),
                                contentDescription = null,
                            )
                        }
                    },
                    label = {
                        Text(text = stringResource(R.string.delete_read_chapters))
                    },
                    modifier = Modifier.tvChipRing(),
                )
            }
        },
        confirmButton = {
            TvTextButton(
                enabled = !isCleaningUp,
                onClick = onDismissRequest,
            ) {
                Text(text = stringResource(R.string.close))
            }
        },
    )
}

@Composable
private fun StorageUsageBar(
    size: Long,
    availableSize: Long,
    modifier: Modifier = Modifier,
) {
    if (size >= 0L && availableSize >= 0L && size + availableSize > 0L) {
        val percent = size.toFloat() / (size + availableSize).toFloat()
        KototoroLinearProgressIndicator(
            progress = { percent },
            modifier = modifier
                .fillMaxWidth()
                .height(18.dp),
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
        )
    } else {
        KototoroLinearProgressIndicator(
            modifier = modifier
                .fillMaxWidth()
                .height(18.dp),
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
        )
    }
}

@Composable
private fun StorageUsageLabel(
    color: Color,
    text: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .height(12.dp)
                .fillMaxWidth(0.04f)
                .background(color, MaterialTheme.shapes.extraSmall),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
