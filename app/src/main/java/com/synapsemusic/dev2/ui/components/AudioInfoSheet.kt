package com.synapsemusic.dev2.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.synapsemusic.dev2.model.AudioRoute
import com.synapsemusic.dev2.model.Track
import com.synapsemusic.dev2.ui.theme.SynapsePrimary
import com.synapsemusic.dev2.ui.theme.SynapseSurface
import com.synapsemusic.dev2.ui.theme.synapseGlassBorder
import com.synapsemusic.dev2.ui.theme.synapseSheetContainerColor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioInfoSheet(
    track: Track,
    currentRoute: AudioRoute,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = synapseSheetContainerColor(),
        tonalElevation = 8.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = null,
                        tint = SynapsePrimary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Audio-Informationen",
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Schließen",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Track summary card
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = SynapseSurface,
                border = synapseGlassBorder(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track.title,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${track.artist} — ${track.album}",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    HiResBadge(quality = track.quality, detailed = true)
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Section 1: Audio Quality & Format
            Text(
                text = "AUDIOQUALITÄT & CODEC",
                color = SynapsePrimary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )

            Spacer(modifier = Modifier.height(10.dp))

            AudioInfoRow(
                icon = Icons.Default.AudioFile,
                label = "Format / Codec",
                value = "${track.quality.format} (${if (track.quality.isLossless) "Lossless" else "Lossy"})"
            )

            AudioInfoRow(
                icon = Icons.Default.Speed,
                label = "Abtastrate (Sample Rate)",
                value = formatSampleRateDetail(track.quality.sampleRate)
            )

            AudioInfoRow(
                icon = Icons.Default.GraphicEq,
                label = "Bit-Tiefe (Bit Depth)",
                value = if (track.quality.bitDepth > 0) "${track.quality.bitDepth}-Bit" else "Unbekannt"
            )

            if (track.quality.bitrateKbps > 0) {
                AudioInfoRow(
                    icon = Icons.Default.Equalizer,
                    label = "Bitrate",
                    value = "${track.quality.bitrateKbps} kbps"
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Section 2: Audio Output & Route
            Text(
                text = "AUDIO-AUSGABE & SIGNALWEG",
                color = SynapsePrimary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )

            Spacer(modifier = Modifier.height(10.dp))

            AudioInfoRow(
                icon = Icons.Default.Headphones,
                label = "Ausgabegerät",
                value = currentRoute.name
            )

            AudioInfoRow(
                icon = Icons.AutoMirrored.Filled.AltRoute,
                label = "Signalweg / Engine",
                value = currentRoute.codecOrDetails ?: "Direct AudioTrack"
            )

            AudioInfoRow(
                icon = Icons.Default.HighQuality,
                label = "Hi-Res DAC Fähigkeit",
                value = if (currentRoute.isHiResCapable) "Bit-Perfect PCM (32-Bit Float)" else "Standard Resampling"
            )

            Spacer(modifier = Modifier.height(20.dp))

            // Section 3: File & Metadata
            Text(
                text = "DATEI- & METADATEN",
                color = SynapsePrimary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )

            Spacer(modifier = Modifier.height(10.dp))

            AudioInfoRow(
                icon = Icons.Default.FolderZip,
                label = "Dateigröße",
                value = formatFileSize(track.sizeBytes)
            )

            AudioInfoRow(
                icon = Icons.Default.Category,
                label = "Genre & Track Nr.",
                value = "${track.genre} • Titel #${track.trackNumber}"
            )

            AudioInfoRow(
                icon = Icons.Default.Folder,
                label = "Dateipfad",
                value = track.path
            )
        }
    }
}

@Composable
private fun AudioInfoRow(
    icon: ImageVector,
    label: String,
    value: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp
            )
            Text(
                text = value,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun formatSampleRateDetail(sampleRateHz: Int): String {
    val khz = sampleRateHz / 1000.0
    val khzStr = if ((khz % 1.0) == 0.0) khz.toInt().toString() else "%.1f".format(khz)
    return "$khzStr kHz ($sampleRateHz Hz)"
}

private fun formatFileSize(bytes: Long): String {
    if (bytes <= 0) return "Unbekannt"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1000.0) {
        "%.2f GB".format(mb / 1024.0)
    } else {
        "%.1f MB".format(mb)
    }
}
