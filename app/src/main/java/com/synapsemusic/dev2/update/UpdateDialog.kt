package com.synapsemusic.dev2.update

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.synapsemusic.dev2.BuildConfig
import com.synapsemusic.dev2.ui.theme.SynapsePrimary
import com.synapsemusic.dev2.ui.theme.SynapseSurface
import com.synapsemusic.dev2.ui.theme.synapseGlassBorder
import com.synapsemusic.dev2.ui.theme.synapseSheetContainerColor

@Composable
fun UpdateDialog(
    state: UpdateViewModel.State,
    onDownload: (GitHubRelease) -> Unit,
    onDismiss: () -> Unit,
    onOpenPermissionSettings: () -> Unit,
    onOpenInBrowser: () -> Unit = {},
    onRetryInstall: () -> Unit = {},
    onCancelDownload: () -> Unit = {},
    onConfirmMeteredDownload: () -> Unit = {}
) {
    when (state) {
        is UpdateViewModel.State.UpdateAvailable -> {
            val release = state.release
            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = synapseSheetContainerColor(),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.SystemUpdate,
                            contentDescription = null,
                            tint = SynapsePrimary,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Update verfügbar",
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp
                        )
                    }
                },
                text = {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState())
                    ) {
                        Text(
                            text = "Version ${release.versionName} ist verfügbar (installiert: ${BuildConfig.VERSION_NAME}).",
                            fontSize = 14.sp
                        )
                        if (release.apkSizeBytes > 0) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Größe: ${formatBytes(release.apkSizeBytes)}",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (release.body.isNotBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Änderungen:",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp
                            )
                            Text(
                                text = release.body.take(1500),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { onDownload(release) },
                        colors = ButtonDefaults.buttonColors(containerColor = SynapsePrimary)
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Herunterladen")
                    }
                },
                dismissButton = {
                    TextButton(onClick = onDismiss) {
                        Text("Später")
                    }
                }
            )
        }

        is UpdateViewModel.State.Downloading -> {
            AlertDialog(
                onDismissRequest = {},
                containerColor = synapseSheetContainerColor(),
                title = { Text("Update wird geladen…", fontWeight = FontWeight.Bold) },
                text = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        LinearProgressIndicator(
                            progress = { state.percent / 100f },
                            modifier = Modifier.fillMaxWidth(),
                            color = SynapsePrimary
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        val text = if (state.totalBytes > 0) {
                            "${state.percent} % (${formatBytes(state.downloadedBytes)} / ${formatBytes(state.totalBytes)})"
                        } else {
                            "${formatBytes(state.downloadedBytes)} geladen"
                        }
                        Text(text = text, fontSize = 13.sp)
                    }
                },
                confirmButton = {},
                dismissButton = {
                    TextButton(onClick = onCancelDownload) { Text("Abbrechen") }
                }
            )
        }

        is UpdateViewModel.State.ConfirmMeteredDownload -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = synapseSheetContainerColor(),
                title = { Text("Mobile Datenverbindung", fontWeight = FontWeight.Bold) },
                text = {
                    Text(
                        text = "Du bist mit einem getakteten Netz (mobile Daten) verbunden. " +
                            "Der Download von Version ${state.release.versionName} verbraucht mobiles Datenvolumen. " +
                            "Möchtest du trotzdem herunterladen?",
                        fontSize = 14.sp
                    )
                },
                confirmButton = {
                    Button(
                        onClick = onConfirmMeteredDownload,
                        colors = ButtonDefaults.buttonColors(containerColor = SynapsePrimary)
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Trotzdem laden")
                    }
                },
                dismissButton = {
                    TextButton(onClick = onDismiss) { Text("Abbrechen") }
                }
            )
        }

        is UpdateViewModel.State.Error -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = synapseSheetContainerColor(),
                title = { Text("Update-Fehler", fontWeight = FontWeight.Bold) },
                text = {
                    Column {
                        Text(text = state.message, fontSize = 14.sp)
                        if (state.message.contains("unbekannter Apps", ignoreCase = true)) {
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = onOpenPermissionSettings,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Zu den Einstellungen")
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = onDismiss) { Text("OK") }
                }
            )
        }

        is UpdateViewModel.State.InstallFailed -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = synapseSheetContainerColor(),
                title = { Text("Installation nicht möglich", fontWeight = FontWeight.Bold) },
                text = {
                    Column {
                        Text(
                            text = state.reason,
                            fontSize = 13.sp
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Du kannst die APK stattdessen im Browser laden und von dort installieren.",
                            fontSize = 14.sp
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = onOpenInBrowser,
                        colors = ButtonDefaults.buttonColors(containerColor = SynapsePrimary)
                    ) {
                        Icon(Icons.Default.Public, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Im Browser öffnen")
                    }
                },
                dismissButton = {
                    TextButton(onClick = onDismiss) { Text("Abbrechen") }
                }
            )
        }

        is UpdateViewModel.State.InstallReady -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = synapseSheetContainerColor(),
                title = { Text("Installation läuft", fontWeight = FontWeight.Bold) },
                text = { Text("Das System-Installationsfenster wurde geöffnet. Bitte bestätige die Installation.", fontSize = 14.sp) },
                confirmButton = {
                    TextButton(onClick = onDismiss) { Text("OK") }
                }
            )
        }

        is UpdateViewModel.State.DownloadDone -> {
            AlertDialog(
                onDismissRequest = {},
                containerColor = synapseSheetContainerColor(),
                title = { Text("Installation wird vorbereitet…", fontWeight = FontWeight.Bold) },
                text = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        CircularProgressIndicator(color = SynapsePrimary)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Die heruntergeladene APK wird geprüft.", fontSize = 13.sp)
                    }
                },
                confirmButton = {}
            )
        }

        is UpdateViewModel.State.InstallDeferred -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                containerColor = synapseSheetContainerColor(),
                title = { Text("Installation pausiert", fontWeight = FontWeight.Bold) },
                text = {
                    Text(
                        text = "Die App war im Hintergrund, als der Download fertig wurde. " +
                            "Android erlaubt den Installer-Start nur aus dem Vordergrund. " +
                            "Starte die Installation jetzt.",
                        fontSize = 14.sp
                    )
                },
                confirmButton = {
                    Button(
                        onClick = onRetryInstall,
                        colors = ButtonDefaults.buttonColors(containerColor = SynapsePrimary)
                    ) {
                        Icon(Icons.Default.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Jetzt installieren")
                    }
                },
                dismissButton = {
                    TextButton(onClick = onDismiss) { Text("Später") }
                }
            )
        }

        else -> {}
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0) return "0 B"
    val units = arrayOf("B", "KB", "MB", "GB")
    var value = bytes.toDouble()
    var unit = 0
    while (value >= 1024 && unit < units.lastIndex) {
        value /= 1024
        unit++
    }
    return if (unit == 0) "${bytes} B" else "%.1f %s".format(value, units[unit])
}
