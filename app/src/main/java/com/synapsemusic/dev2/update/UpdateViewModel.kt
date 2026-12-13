package com.synapsemusic.dev2.update

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.synapsemusic.dev2.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

class UpdateViewModel(application: Application) : AndroidViewModel(application) {

    private val context: Context get() = getApplication<Application>().applicationContext

    sealed class State {
        object Idle : State()
        object Checking : State()
        data class UpdateAvailable(val release: GitHubRelease) : State()
        data class Downloading(val percent: Int, val downloadedBytes: Long, val totalBytes: Long) : State()
        data class DownloadDone(val file: File) : State()
        data class InstallReady(val file: File) : State()
        data class InstallFailed(val release: GitHubRelease) : State()
        data class Error(val message: String) : State()
        object UpToDate : State()
    }

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state.asStateFlow()

    private var lastCheckTime = 0L
    private var currentRelease: GitHubRelease? = null

    fun checkForUpdate(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && now - lastCheckTime < 60_000L) return // max. 1x pro Minute
        lastCheckTime = now

        viewModelScope.launch {
            _state.value = State.Checking
            when (val result = GitHubUpdateChecker.checkForUpdate(BuildConfig.VERSION_NAME)) {
                is UpdateCheckResult.UpdateAvailable -> {
                    currentRelease = result.release
                    if (result.release.apkDownloadUrl != null) {
                        _state.value = State.UpdateAvailable(result.release)
                    } else {
                        // Release existiert, aber kein APK-Asset -> nur Hinweis
                        _state.value = State.Error(
                            "Version ${result.release.versionName} ist verfügbar, aber es wurde keine APK-Datei im Release gefunden."
                        )
                    }
                }
                is UpdateCheckResult.UpToDate -> _state.value = State.UpToDate
                is UpdateCheckResult.Error -> _state.value = State.Error(result.message)
            }
        }
    }

    fun downloadUpdate(release: GitHubRelease) {
        currentRelease = release
        val url = release.apkDownloadUrl ?: run {
            _state.value = State.Error("Kein Download-Link verfügbar")
            return
        }
        viewModelScope.launch {
            ApkDownloader.downloadApk(context, url, release.versionName).collect { dlState ->
                when (dlState) {
                    is DownloadState.Progress -> _state.value = State.Downloading(
                        dlState.percent, dlState.downloadedBytes, dlState.totalBytes
                    )
                    is DownloadState.Done -> {
                        _state.value = State.DownloadDone(dlState.file)
                        prepareInstall(dlState.file)
                    }
                    is DownloadState.Error -> _state.value = State.Error(dlState.message)
                    is DownloadState.Idle -> {}
                }
            }
        }
    }

    private fun prepareInstall(file: File) {
        if (!UpdateInstaller.canRequestPackageInstalls(context)) {
            _state.value = State.Error("Bitte erlaube \"Installieren unbekannter Apps\" in den Systemeinstellungen.")
            return
        }
        val release = currentRelease
        // Primär: System-Paketinstaller direkt per ACTION_VIEW öffnen (zuverlässig)
        // Fallback: PackageInstaller-Session
        val ok = UpdateInstaller.openWithSystemInstaller(context, file) ||
            UpdateInstaller.installApk(context, file)
        _state.value = if (ok) {
            State.InstallReady(file)
        } else if (release != null) {
            State.InstallFailed(release)
        } else {
            State.Error("Installations-Session konnte nicht gestartet werden")
        }
    }

    /** Fallback: APK bzw. Release-Seite im Browser öffnen. */
    fun openReleaseInBrowser() {
        val release = currentRelease ?: return
        val url = release.apkDownloadUrl
            ?: "https://github.com/Chris140280/SynapseMusic/releases/tag/${release.tagName}"
        UpdateInstaller.openInBrowser(context, url)
    }

    fun openInstallPermissionSettings() {
        UpdateInstaller.openInstallPermissionSettings(context)
    }

    fun dismiss() {
        _state.value = State.Idle
    }

    fun resetToUpdateAvailable() {
        val current = _state.value
        if (current is State.Downloading || current is State.DownloadDone ||
            current is State.InstallReady || current is State.Error) {
            // zurück zur Update-Verfügbar-Ansicht wird vom UI über release gemerkt
        }
    }
}
