package org.skepsun.kototoro.settings.about

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint
import org.skepsun.kototoro.core.ui.BaseComposeActivity
import org.skepsun.kototoro.core.util.ext.getDisplayMessage
import org.skepsun.kototoro.core.util.ext.observeEvent

@AndroidEntryPoint
class AppUpdateActivity : BaseComposeActivity() {

    private val viewModel: AppUpdateViewModel by viewModels()
    private var operationErrorMessage by mutableStateOf<String?>(null)
    private val installPermission = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (Build.VERSION.SDK_INT >= 26 && packageManager.canRequestPackageInstalls()) {
            viewModel.installIntent.value?.let(::launchInstaller)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        viewModel.onError.observeEvent(this) { operationErrorMessage = it.getDisplayMessage(resources) }
        setComposeContent {
            val nextVersion = viewModel.nextVersion.collectAsStateWithLifecycle().value
            val isLoading = viewModel.isLoading.collectAsStateWithLifecycle().value
            val downloadProgress = viewModel.downloadProgress.collectAsStateWithLifecycle().value
            val downloadState = viewModel.downloadState.collectAsStateWithLifecycle().value
            val selectedMirror = viewModel.selectedMirror.collectAsStateWithLifecycle().value
            val mirrorOptions = viewModel.mirrorOptions.collectAsStateWithLifecycle().value
            val mirrorProbeState = viewModel.mirrorProbeState.collectAsStateWithLifecycle().value
            val selectedSource = viewModel.selectedSource.collectAsStateWithLifecycle().value
            val sourceProbes = viewModel.sourceProbes.collectAsStateWithLifecycle().value
            val updateMessage = viewModel.updateMessage.collectAsStateWithLifecycle().value

            AppUpdateScreen(
                version = nextVersion,
                isLoading = isLoading,
                downloadProgress = downloadProgress,
                downloadState = downloadState,
                updateMessage = updateMessage,
                operationErrorMessage = operationErrorMessage,
                mirrorOptions = mirrorOptions,
                selectedMirror = selectedMirror,
                selectedSource = selectedSource,
                sourceProbes = sourceProbes,
                mirrorProbeState = mirrorProbeState,
                onSourceSelected = viewModel::setSource,
                onMirrorSelected = viewModel::setMirror,
                onProbeMirrors = viewModel::probeMirrors,
                onCancelMirrorProbes = viewModel::cancelMirrorProbes,
                onSelectFastestMirror = viewModel::selectFastestMirror,
                onRetry = { operationErrorMessage = null; viewModel.retry() },
                onCancel = ::finishAfterTransition,
                onUpdate = ::doUpdate,
            )
        }
    }

    private fun doUpdate() {
        operationErrorMessage = null
        val installer = viewModel.installIntent.value
        if (installer == null) {
            viewModel.startDownload()
        } else if (Build.VERSION.SDK_INT >= 26 && !packageManager.canRequestPackageInstalls()) {
            try {
                installPermission.launch(Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    android.net.Uri.fromParts("package", packageName, null)))
            } catch (e: ActivityNotFoundException) {
                operationErrorMessage = e.getDisplayMessage(resources)
            }
        } else {
            launchInstaller(installer)
        }
    }

    private fun launchInstaller(intent: Intent) {
        try {
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            operationErrorMessage = e.getDisplayMessage(resources)
        }
    }
}
