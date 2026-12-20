package com.synapsemusic.dev2.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Arrays

sealed class InstallResult {
    data object Success : InstallResult()
    data class Failure(val message: String) : InstallResult()
}

object UpdateInstaller {

    private const val TAG = "SynapseUpdate"

    fun canRequestPackageInstalls(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true // Vor Android 8.0 keine Einschränkung
        }
    }

    fun openInstallPermissionSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
        }
    }

    /**
     * Öffnet den System-Paketinstaller direkt per ACTION_VIEW + FileProvider.
     * Muss auf dem Main-Thread und bei sichtbarer App aufgerufen werden,
     * sonst blockiert Android den Activity-Start still.
     */
    fun openWithSystemInstaller(context: Context, apkFile: File): InstallResult {
        if (!apkFile.exists() || apkFile.length() <= 0L) {
            return InstallResult.Failure("APK-Datei fehlt oder ist leer: ${apkFile.absolutePath}")
        }
        return try {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION
            }
            context.startActivity(intent)
            Log.i(TAG, "System-Installer per ACTION_VIEW gestartet (${apkFile.name}, ${apkFile.length()} Bytes)")
            InstallResult.Success
        } catch (e: Exception) {
            Log.e(TAG, "ACTION_VIEW-Installer fehlgeschlagen", e)
            InstallResult.Failure(
                "System-Installer konnte nicht geöffnet werden: ${e.localizedMessage ?: e.javaClass.simpleName}"
            )
        }
    }

    /**
     * Startet die System-Installations-Session für die heruntergeladene APK.
     * Läuft komplett auf Dispatchers.IO – das Kopieren der APK darf den Main-Thread nicht blockieren.
     * Die APK muss mit demselben Signatur-Key signiert sein wie die laufende App,
     * sonst verweigert Android die Installation.
     */
    suspend fun installApk(context: Context, apkFile: File): InstallResult = withContext(Dispatchers.IO) {
        if (!apkFile.exists() || apkFile.length() <= 0L) {
            return@withContext InstallResult.Failure("APK-Datei fehlt oder ist leer: ${apkFile.absolutePath}")
        }

        return@withContext try {
            val packageInstaller = context.packageManager.packageInstaller
            // Default USER_ACTION_REQUIRED: session.commit() öffnet den System-Paketinstaller.
            // USER_ACTION_NOT_REQUIRED (ab API 31) würde den Dialog unterdrücken.
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
            val sessionId = packageInstaller.createSession(params)
            val session = packageInstaller.openSession(sessionId)

            session.openWrite("synapse_update", 0, apkFile.length()).use { output ->
                apkFile.inputStream().use { input ->
                    input.copyTo(output)
                }
                session.fsync(output)
            }

            val intent = Intent(context, UpdateInstallReceiver::class.java).apply {
                action = UpdateInstallReceiver.ACTION_INSTALL_COMPLETE
                putExtra(PackageInstaller.EXTRA_SESSION_ID, sessionId)
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                sessionId,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            )

            session.commit(pendingIntent.intentSender)
            Log.i(TAG, "PackageInstaller-Session committed (ID $sessionId)")
            InstallResult.Success
        } catch (e: Exception) {
            Log.e(TAG, "PackageInstaller-Session fehlgeschlagen", e)
            InstallResult.Failure(
                "Installations-Session fehlgeschlagen: ${e.localizedMessage ?: e.javaClass.simpleName}"
            )
        }
    }

    /**
     * Prüft die heruntergeladene APK vor der Installation:
     * gültige APK-Datei, passendes Paket, neuere Version, gleiche Signatur.
     * Aufrufer muss einen IO-Thread sicherstellen (PackageManager-Zugriffe).
     */
    fun validateApk(context: Context, apkFile: File): InstallResult {
        if (!apkFile.exists() || apkFile.length() <= 0L) {
            return InstallResult.Failure("APK-Datei fehlt oder ist leer: ${apkFile.absolutePath}")
        }

        val packageManager = context.packageManager
        val archiveInfo = try {
            getPackageInfoWithSignatures(packageManager, apkFile.absolutePath, isArchive = true)
        } catch (e: Exception) {
            Log.e(TAG, "APK-Validierung: Archiv-Info nicht lesbar", e)
            null
        }
        if (archiveInfo == null) {
            return InstallResult.Failure(
                "Die heruntergeladene Datei ist keine gültige APK (Download beschädigt oder kein APK-Asset)."
            )
        }
        if (archiveInfo.packageName != context.packageName) {
            return InstallResult.Failure(
                "Paket-Konflikt: Die APK gehört zu „${archiveInfo.packageName}“, installiert ist „${context.packageName}“."
            )
        }

        val installedInfo = try {
            getPackageInfoWithSignatures(packageManager, context.packageName, isArchive = false)
        } catch (e: Exception) {
            Log.e(TAG, "APK-Validierung: Installierte App-Info nicht lesbar", e)
            null
        }
        if (installedInfo == null) {
            return InstallResult.Failure("Info der installierten App konnte nicht gelesen werden.")
        }

        val archiveVersion = PackageInfoCompat.getLongVersionCode(archiveInfo)
        val installedVersion = PackageInfoCompat.getLongVersionCode(installedInfo)
        if (archiveVersion <= installedVersion) {
            return InstallResult.Failure(
                "Versions-Konflikt: Die APK (VersionCode $archiveVersion) ist nicht neuer als die installierte App (VersionCode $installedVersion)."
            )
        }

        if (!signaturesMatch(archiveInfo, installedInfo)) {
            return InstallResult.Failure(
                "Signatur-Konflikt: Die APK wurde mit einem anderen Schlüssel signiert als die installierte App. " +
                    "Bitte die zum installierten Build passende APK verwenden."
            )
        }

        Log.i(TAG, "APK-Validierung erfolgreich: ${archiveInfo.packageName} VersionCode $archiveVersion > $installedVersion")
        return InstallResult.Success
    }

    private fun getPackageInfoWithSignatures(
        packageManager: PackageManager,
        pathOrPackage: String,
        isArchive: Boolean
    ): PackageInfo? {
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }
        return if (isArchive) {
            packageManager.getPackageArchiveInfo(pathOrPackage, flags)
        } else {
            packageManager.getPackageInfo(pathOrPackage, flags)
        }
    }

    private fun signaturesMatch(archiveInfo: PackageInfo, installedInfo: PackageInfo): Boolean {
        val archiveCerts = signingCertificates(archiveInfo)
        val installedCerts = signingCertificates(installedInfo)
        if (archiveCerts.isEmpty() || installedCerts.isEmpty()) {
            // Signatur-Infos nicht verfügbar – Prüfung überspringen statt zu blockieren.
            Log.w(TAG, "Signatur-Prüfung übersprungen: Zertifikate nicht lesbar")
            return true
        }
        return archiveCerts.any { archiveCert ->
            installedCerts.any { installedCert ->
                Arrays.equals(archiveCert.toByteArray(), installedCert.toByteArray())
            }
        }
    }

    private fun signingCertificates(info: PackageInfo): Array<Signature> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.apkContentsSigners ?: emptyArray()
        } else {
            @Suppress("DEPRECATION")
            info.signatures ?: emptyArray()
        }
    }

    /** Öffnet eine URL (APK-Download oder Release-Seite) im Browser — Fallback für den Installer. */
    fun openInBrowser(context: Context, url: String) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Browser-Öffnen fehlgeschlagen für $url", e)
        }
    }

    fun apkContentUri(context: Context, apkFile: File): Uri {
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
    }
}
