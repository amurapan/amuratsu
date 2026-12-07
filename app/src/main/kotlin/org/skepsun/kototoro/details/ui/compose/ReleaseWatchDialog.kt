package org.skepsun.kototoro.details.ui.compose

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.skepsun.kototoro.R
import org.skepsun.kototoro.core.model.getTitle
import org.skepsun.kototoro.parsers.model.Content
import org.skepsun.kototoro.parsers.util.runCatchingCancellable
import org.skepsun.kototoro.tracker.work.ReleaseWatch
import org.skepsun.kototoro.tracker.work.ReleaseWatchWorker

@Composable
internal fun ReleaseWatchDialog(matches: List<Content>, initial: String, close: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selected by remember { mutableIntStateOf(0) }
    val work = matches.getOrNull(selected) ?: return
    var number by remember { mutableStateOf(initial.takeIf { it.toFloatOrNull() != null }.orEmpty()) }
    var volume by remember { mutableStateOf("") }
    var voice by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    val n = number.replace(',', '.').toFloatOrNull()?.takeIf { it > 0 && it.isFinite() }
    val v = volume.toIntOrNull()
    val watch = n?.let { ReleaseWatch(it, v, voice.trim()) }
    val prefs = remember(context) { context.getSharedPreferences(ReleaseWatchWorker.STORE, 0) }
    val active = watch?.key(work)?.let(prefs::contains) == true
    fun toggle() { if (watch != null && !busy) scope.launch {
        busy = true
        runCatchingCancellable { ReleaseWatchWorker.toggle(context, work, watch) }
            .onSuccess { close() }.onFailure { message = context.getString(R.string.error_occurred) }
        busy = false
    } }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) toggle() else message = context.getString(R.string.watch_permission)
    }
    AlertDialog(onDismissRequest = close, title = { Text(stringResource(R.string.release_watches)) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            matches.forEachIndexed { index, source ->
                FilterChip(index == selected, { selected = index }, { Text(source.source.getTitle(context)) })
            }
            OutlinedTextField(number, { number = it.take(10) }, singleLine = true, label = { Text(stringResource(R.string.watch_number)) })
            OutlinedTextField(volume, { volume = it.filter(Char::isDigit).take(4) }, singleLine = true, label = { Text(stringResource(R.string.watch_volume)) })
            if (work.source.contentType.name.contains("VIDEO")) OutlinedTextField(voice, { voice = it.take(80) },
                singleLine = true, label = { Text(stringResource(R.string.watch_audio)) })
            if (message.isNotBlank()) Text(message)
        }
    }, confirmButton = { TextButton({
        if (!active && Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            permission.launch(Manifest.permission.POST_NOTIFICATIONS) else toggle()
    }, enabled = !busy && watch != null && (volume.isBlank() || v != null)) {
        Text(stringResource(if (active) R.string.watch_remove else R.string.watch_start))
    } }, dismissButton = { TextButton(close) { Text(stringResource(R.string.close)) } })
}
