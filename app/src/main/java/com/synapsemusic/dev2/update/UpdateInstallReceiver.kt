package com.synapsemusic.dev2.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.widget.Toast
import java.io.File

class UpdateInstallReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_INSTALL_COMPLETE) return

        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val message = when (status) {
            PackageInstaller.STATUS_SUCCESS -> "Update erfolgreich installiert — App wird neu gestartet"
            PackageInstaller.STATUS_PENDING_USER_ACTION -> null // System-Dialog wird angezeigt
            PackageInstaller.STATUS_FAILURE -> "Installation fehlgeschlagen"
            PackageInstaller.STATUS_FAILURE_ABORTED -> "Installation abgebrochen"
            PackageInstaller.STATUS_FAILURE_BLOCKED -> "Installation blockiert"
            PackageInstaller.STATUS_FAILURE_CONFLICT -> "Konflikt mit installierter Version"
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> "APK nicht kompatibel mit diesem Gerät"
            PackageInstaller.STATUS_FAILURE_INVALID -> "APK-Datei ungültig oder beschädigt"
            PackageInstaller.STATUS_FAILURE_STORAGE -> "Nicht genug Speicherplatz"
            else -> "Installation fehlgeschlagen (Status $status)"
        }

        if (message != null) {
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        }

        // Nach erfolgreichem Update die App neu starten
        if (status == PackageInstaller.STATUS_SUCCESS) {
            try {
                val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
                launchIntent?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (launchIntent != null) context.startActivity(launchIntent)
            } catch (_: Exception) {
            }
        }

        // Aufräumen der heruntergeladenen APK
        try {
            File(context.cacheDir, "updates").listFiles()?.forEach { it.delete() }
        } catch (_: Exception) {}
    }

    companion object {
        const val ACTION_INSTALL_COMPLETE = "com.synapsemusic.dev2.update.INSTALL_COMPLETE"
    }
}
