package com.synapsemusic.dev2.update

import android.content.Context
import android.util.Log
import com.synapsemusic.dev2.AppConstants
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

sealed class DownloadState {
    object Idle : DownloadState()
    data class Progress(val percent: Int, val downloadedBytes: Long, val totalBytes: Long) : DownloadState()
    data class Done(val file: File) : DownloadState()
    data class Error(val message: String) : DownloadState()
}

object ApkDownloader {

    private const val TAG = "SynapseUpdate"
    private const val MAX_APK_BYTES = 200L * 1024L * 1024L // 200 MB Sicherheitslimit

    fun downloadApk(
        context: Context,
        downloadUrl: String,
        versionName: String
    ): Flow<DownloadState> = flow {
        emit(DownloadState.Progress(0, 0L, 0L))
        try {
            val conn = (URL(downloadUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", AppConstants.USER_AGENT)
                setRequestProperty("Accept", "application/vnd.android.package-archive, application/octet-stream")
            }

            if (conn.responseCode !in 200..299) {
                Log.e(TAG, "APK-Download fehlgeschlagen: HTTP ${conn.responseCode} für $downloadUrl")
                emit(DownloadState.Error("Download fehlgeschlagen: HTTP ${conn.responseCode}"))
                return@flow
            }

            val totalBytes = conn.contentLengthLong.coerceAtLeast(0L)

            val updatesDir = File(context.cacheDir, "updates").apply { if (!exists()) mkdirs() }
            val targetFile = File(updatesDir, "synapse_update_$versionName.apk")
            if (targetFile.exists()) targetFile.delete()

            conn.inputStream.use { input ->
                FileOutputStream(targetFile).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var downloaded = 0L
                    var lastPercent = -1
                    while (true) {
                        // kooperativer Abbruch: reagiert auch ohne Progress-Emits
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        if (downloaded > MAX_APK_BYTES) {
                            targetFile.delete()
                            emit(DownloadState.Error("APK überschreitet 200 MB Limit"))
                            return@flow
                        }
                        val percent = if (totalBytes > 0) {
                            (downloaded * 100 / totalBytes).toInt().coerceIn(0, 100)
                        } else {
                            -1
                        }
                        if (percent != lastPercent) {
                            lastPercent = percent
                            emit(DownloadState.Progress(percent.coerceAtLeast(0), downloaded, totalBytes))
                        }
                    }
                }
            }

            if (targetFile.exists() && targetFile.length() > 0L) {
                Log.i(TAG, "APK-Download abgeschlossen: ${targetFile.name} (${targetFile.length()} Bytes)")
                emit(DownloadState.Done(targetFile))
            } else {
                emit(DownloadState.Error("APK-Datei ist leer"))
            }
        } catch (e: Exception) {
            Log.e(TAG, "APK-Download-Exception", e)
            emit(DownloadState.Error(e.localizedMessage ?: "Download-Fehler"))
        }
    }.flowOn(Dispatchers.IO)

    suspend fun cleanupOldDownloads(context: Context) = withContext(Dispatchers.IO) {
        try {
            File(context.cacheDir, "updates").listFiles()?.forEach { it.delete() }
        } catch (_: Exception) {}
    }
}
