package com.synapsemusic.dev2.update

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.lifecycle.viewModelScope
import com.synapsemusic.dev2.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class UpdateViewModel(application: Application) : AndroidViewModel(application) {

    private val context: Context get() = getApplication<Application>().applicationContext

    sealed class State {
        object Idle : State()
        object Checking : State()
        data class UpdateAvailable(val release: GitHubRelease) : State()
        data class Downloading(val percent: Int, val downloadedBytes: Long, val totalBytes: Long) : State()
        data class ConfirmMeteredDownload(val release: GitHubRelease) : State()
        data class DownloadDone(val file: File) : State()
        data class InstallReady(val file: File) : State()
        data class InstallDeferred(val file: File) : State()
        data class InstallFailed(val release: GitHubRelease, val reason: String) : State()
        data class Error(val message: String) : State()
        object UpToDate : State()
    }

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state.asStateFlow()

    private var lastCheckTime = 0L
    private var currentRelease: GitHubRelease? = null
    private var downloadJob: Job? = null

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
        if (release.apkDownloadUrl == null) {
            _state.value = State.Error("Kein Download-Link verfügbar")
            return
        }
        if (isMeteredNetwork()) {
            _state.value = State.ConfirmMeteredDownload(release)
            return
        }
        startDownload(release)
    }

    /** Nutzer hat den Mobilfunk-Hinweis bestätigt – Download trotz getakteter Verbindung starten. */
    fun confirmMeteredDownload() {
        val release = (_state.value as? State.ConfirmMeteredDownload)?.release ?: return
        startDownload(release)
    }

    private fun startDownload(release: GitHubRelease) {
        val url = release.apkDownloadUrl ?: return
        downloadJob?.cancel()
        downloadJob = viewModelScope.launch {
            // Alte APKs aus vorherigen Update-Versuchen entfernen, bevor die neue geladen wird
            ApkDownloader.cleanupOldDownloads(context)
            ApkDownloader.downloadApk(context, url, release.versionName).collect { dlState ->
                when (dlState) {
                    is DownloadState.Progress -> _state.value = State.Downloading(
                        dlState.percent, dlState.downloadedBytes, dlState.totalBytes
                    )
                    is DownloadState.Done -> prepareInstall(dlState.file)
                    is DownloadState.Error -> _state.value = State.Error(dlState.message)
                    is DownloadState.Idle -> {}
                }
            }
        }
    }

    /** Bricht einen laufenden Download ab und räumt die Teil-Datei auf. */
    fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null
        _state.value = State.Idle
        viewModelScope.launch {
            ApkDownloader.cleanupOldDownloads(context)
        }
    }

    private fun isMeteredNetwork(): Boolean {
        val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val capabilities = connectivityManager.getNetworkCapabilities(connectivityManager.activeNetwork)
            ?: return false
        return !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    /**
     * Bereitet die Installation vor: Validierung auf IO, dann Installer-Start
     * auf dem Main-Thread – aber nur, wenn die App im Vordergrund ist.
     * Sonst wird die Installation aufgeschoben (State.InstallDeferred).
     */
    private fun prepareInstall(file: File) {
        viewModelScope.launch {
            _state.value = State.DownloadDone(file)
            Log.i(TAG, "Installation vorbereitet für ${file.name} (${file.length()} Bytes)")

            if (!UpdateInstaller.canRequestPackageInstalls(context)) {
                _state.value = State.Error("Bitte erlaube \"Installieren unbekannter Apps\" in den Systemeinstellungen.")
                return@launch
            }

            val validation = withContext(Dispatchers.IO) {
                UpdateInstaller.validateApk(context, file)
            }
            if (validation is InstallResult.Failure) {
                Log.w(TAG, "APK-Validierung fehlgeschlagen: ${validation.message}")
                _state.value = State.Error(validation.message)
                return@launch
            }

            if (!isAppInForeground()) {
                Log.i(TAG, "App im Hintergrund – Installation aufgeschoben")
                _state.value = State.InstallDeferred(file)
                return@launch
            }

            startInstall(file)
        }
    }

    /** Startet den Installer – muss bei sichtbarer App auf dem Main-Thread laufen. */
    private suspend fun startInstall(file: File) {
        when (val primary = UpdateInstaller.openWithSystemInstaller(context, file)) {
            is InstallResult.Success -> {
                _state.value = State.InstallReady(file)
            }
            is InstallResult.Failure -> {
                Log.w(TAG, "Primärer Installer fehlgeschlagen: ${primary.message} – Fallback PackageInstaller")
                when (val fallback = UpdateInstaller.installApk(context, file)) {
                    is InstallResult.Success -> _state.value = State.InstallReady(file)
                    is InstallResult.Failure -> {
                        val release = currentRelease
                        val reason = "${primary.message}\nFallback: ${fallback.message}"
                        _state.value = if (release != null) {
                            State.InstallFailed(release, reason)
                        } else {
                            State.Error(reason)
                        }
                    }
                }
            }
        }
    }

    /** Erneuter Installationsversuch aus State.InstallDeferred (App wieder im Vordergrund). */
    fun retryInstall() {
        val current = _state.value
        if (current is State.InstallDeferred) {
            prepareInstall(current.file)
        }
    }

    private fun isAppInForeground(): Boolean {
        return ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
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

    private companion object {
        const val TAG = "SynapseUpdate"
    }
}
