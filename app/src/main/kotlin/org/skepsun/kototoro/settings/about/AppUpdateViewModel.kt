package org.skepsun.kototoro.settings.about

import org.skepsun.kototoro.BuildConfig
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.os.Environment
import android.content.pm.PackageManager
import androidx.core.content.pm.PackageInfoCompat
import java.io.File
import java.security.MessageDigest
import androidx.core.net.toUri
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import org.skepsun.kototoro.R
import org.skepsun.kototoro.core.github.AppUpdateRepository
import org.skepsun.kototoro.core.github.AppUpdateSource
import org.skepsun.kototoro.core.github.AppUpdateSourceProbe
import org.skepsun.kototoro.core.github.GitHubMirrorCatalogRepository
import org.skepsun.kototoro.core.prefs.AppSettings
import org.skepsun.kototoro.core.prefs.GitHubMirrorCatalog
import org.skepsun.kototoro.core.prefs.GitHubMirrorEntry
import org.skepsun.kototoro.core.prefs.GitHubMirrorProbeResult
import org.skepsun.kototoro.core.prefs.GitHubMirrorProbeState
import org.skepsun.kototoro.core.prefs.displayName
import org.skepsun.kototoro.core.ui.BaseViewModel
import org.skepsun.kototoro.extensions.repo.applyGitHubMirror
import javax.inject.Inject

@HiltViewModel
class AppUpdateViewModel @Inject constructor(
    private val repository: AppUpdateRepository,
    private val settings: AppSettings,
    private val mirrorRepository: GitHubMirrorCatalogRepository,
    @ApplicationContext private val context: Context,
) : BaseViewModel() {

    val nextVersion = repository.observeAvailableUpdate()
    val selectedSource = MutableStateFlow(
        repository.defaultSource.takeIf { it != AppUpdateSource.GITCODE } ?: AppUpdateSource.GITHUB,
    )
    val sourceProbes = MutableStateFlow<Map<AppUpdateSource, AppUpdateSourceProbe>>(emptyMap())
    val selectedMirror = MutableStateFlow(settings.gitHubMirrorId)

    val mirrorEntries: StateFlow<List<GitHubMirrorEntry>> = mirrorRepository.entries
    val mirrorProbeState: StateFlow<GitHubMirrorProbeState> = mirrorRepository.probeState
    val mirrorProbeResults: StateFlow<Map<String, GitHubMirrorProbeResult>> = mirrorRepository.probeResults

    val mirrorOptions = combine(
        mirrorRepository.entries,
        mirrorRepository.probeResults,
        mirrorRepository.probeState,
    ) { entries, probeResults, probeState ->
        val fastestId = (probeState as? GitHubMirrorProbeState.Finished)?.fastestId
        entries.map { entry ->
            AppUpdateMirrorOption(
                id = entry.id,
                name = entry.displayName(context),
                probeResult = probeResults[entry.id],
                isFastest = entry.id == fastestId,
            )
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val downloadProgress = MutableStateFlow(-1f)
    val downloadState = MutableStateFlow(DownloadManager.STATUS_PENDING)
    val installIntent = MutableStateFlow<Intent?>(null)
    val updateMessage = MutableStateFlow<String?>(null)
    private val pending = context.getSharedPreferences("app_update_download", Context.MODE_PRIVATE)
    private var downloadJob: Job? = null

    private val downloadManager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
    private val appName = context.getString(R.string.app_name)
    private var sourceLoadJob: Job? = null

    init {
        val id = pending.getLong("id", -1)
        if (!BuildConfig.FDROID_BUILD && id >= 0) {
            if (pending.getInt("fromVersion", -1) == BuildConfig.VERSION_CODE) {
                monitor(id)
            } else {
                discard(id)
            }
        }
        if (!BuildConfig.FDROID_BUILD && nextVersion.value == null) {
            loadSource(selectedSource.value, showEmptyMessage = true)
        }
    }

    fun setSource(source: AppUpdateSource) {
        if (source == AppUpdateSource.GITCODE || source == selectedSource.value) {
            return
        }
        settings.appUpdateSource = source
        selectedSource.value = source
        loadSource(source, showEmptyMessage = true)
    }

    fun probeMirrors() {
        mirrorRepository.probeMirrors()
    }

    fun cancelMirrorProbes() {
        mirrorRepository.cancelProbes()
    }

    fun selectFastestMirror() {
        val fastestId = (mirrorRepository.probeState.value as? GitHubMirrorProbeState.Finished)?.fastestId
        if (fastestId != null) {
            setMirror(fastestId)
        }
    }

    fun retry() {
        loadSource(selectedSource.value, showEmptyMessage = true)
    }

    fun startDownload() {
        if (BuildConfig.FDROID_BUILD) return
        if (downloadJob?.isActive == true || installIntent.value != null) return
        val version = nextVersion.value ?: return
        downloadJob = launchLoadingJob(Dispatchers.IO) {
            val url = applyMirror(version.apkUrl).toUri()
            val title = "$appName v${version.name}"
            val fileName = "Amuratsu-${version.id}.apk"
            val directory = requireNotNull(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS))
            File(directory, fileName).delete()
            val request = DownloadManager.Request(url)
                .setTitle(title)
                .setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, fileName)
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
                .setMimeType("application/vnd.android.package-archive")
            val downloadId = downloadManager.enqueue(request)
            pending.edit().putLong("id", downloadId).putString("file", fileName).putString("name", version.name)
                .putString("digest", version.sha256).putInt("fromVersion", BuildConfig.VERSION_CODE).commit()
            watch(downloadId)
        }
    }

    fun setMirror(mirror: String) {
        settings.gitHubMirrorId = mirror
        selectedMirror.value = mirror
    }

    private fun loadSource(source: AppUpdateSource, showEmptyMessage: Boolean) {
        sourceLoadJob?.cancel()
        updateMessage.value = null
        sourceLoadJob = launchLoadingJob(Dispatchers.Default) {
            val update = repository.checkForUpdate(source)
            if (showEmptyMessage && update == null) {
                updateMessage.value = context.getString(R.string.app_update_source_no_release)
            }
        }
    }

    private fun monitor(id: Long) {
        downloadJob = launchLoadingJob(Dispatchers.IO) { watch(id) }
    }

    private fun discard(id: Long) {
        downloadManager.remove(id)
        pending.edit().clear().apply()
        installIntent.value = null
    }

    private suspend fun watch(id: Long) {
        try {
            val query = DownloadManager.Query().setFilterById(id)
            while (currentCoroutineContext().isActive) {
                val status = downloadManager.query(query).use { cursor ->
                    check(cursor.moveToFirst()) { context.getString(R.string.update_download_missing) }
                    val total = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                    val downloaded = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                    downloadProgress.value = if (total > 0) (downloaded.toFloat() / total).coerceIn(0f, 1f) else -1f
                    cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                }
                if (status == DownloadManager.STATUS_SUCCESSFUL) {
                    installIntent.value = verifiedInstaller(id)
                    downloadState.value = status
                    return
                }
                downloadState.value = status
                check(status != DownloadManager.STATUS_FAILED) { context.getString(R.string.update_download_missing) }
                delay(650)
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            discard(id)
            downloadState.value = DownloadManager.STATUS_FAILED
            throw e
        }
    }

    @Suppress("DEPRECATION")
    private fun verifiedInstaller(id: Long): Intent {
        val file = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), requireNotNull(pending.getString("file", null)))
        val message = context.getString(R.string.update_verification_failed)
        pending.getString("digest", null)?.let { expected ->
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().buffered().use { stream ->
                val buffer = ByteArray(65536)
                while (true) {
                    val size = stream.read(buffer)
                    if (size < 0) break
                    digest.update(buffer, 0, size)
                }
            }
            check(digest.digest().joinToString("") { "%02x".format(it) }.equals(expected, true)) { message }
        }
        val pm = context.packageManager
        val archive = checkNotNull(pm.getPackageArchiveInfo(file.path, PackageManager.GET_SIGNATURES)) { message }
        val installed = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
        check(archive.packageName == installed.packageName && archive.versionName == pending.getString("name", null) &&
            PackageInfoCompat.getLongVersionCode(archive) > PackageInfoCompat.getLongVersionCode(installed) &&
            !archive.signatures.isNullOrEmpty() && archive.signatures?.toSet() == installed.signatures?.toSet()) { message }
        val uri = checkNotNull(downloadManager.getUriForDownloadedFile(id)) { message }
        return Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    private fun applyMirror(url: String): String {
        val entry = mirrorRepository.entry(selectedMirror.value) ?: GitHubMirrorCatalog.NATIVE
        return applyGitHubMirror(url, entry)
    }
}
