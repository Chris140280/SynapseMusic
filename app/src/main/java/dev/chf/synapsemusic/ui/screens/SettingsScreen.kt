package dev.chf.synapsemusic.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chf.synapsemusic.model.MusicFolder
import dev.chf.synapsemusic.ui.components.FolderItemRow
import dev.chf.synapsemusic.ui.theme.SynapsePrimary
import dev.chf.synapsemusic.ui.theme.SynapseSurfaceVariant
import java.util.Locale

@Composable
fun SettingsScreen(
    selectedFolders: List<MusicFolder> = emptyList(),
    isFilterByFolderEnabled: Boolean = false,
    onAddFolderUri: (Uri) -> Unit = {},
    onRemoveFolder: (MusicFolder) -> Unit = {},
    onToggleFilterByFolder: (Boolean) -> Unit = {},
    onRescanLibrary: () -> Unit = {},
    equalizerEnabled: Boolean = true,
    equalizerBands: List<Float> = listOf(0f, 0f, 0f, 0f, 0f),
    equalizerLabels: List<String> = listOf("60 Hz", "230 Hz", "910 Hz", "3.6 kHz", "14 kHz"),
    equalizerPresets: List<String> = emptyList(),
    selectedPresetIndex: Int = -1,
    onEqualizerToggle: (Boolean) -> Unit = {},
    onEqualizerBandChange: (Int, Float) -> Unit = { _, _ -> },
    onEqualizerPresetSelect: (Int) -> Unit = {},
    onEqualizerReset: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var bitPerfectEnabled by remember { mutableStateOf(true) }
    var pauseOnUnplug by remember { mutableStateOf(true) }
    var highResOffload by remember { mutableStateOf(true) }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            onAddFolderUri(uri)
        }
    }

    val scrollState = rememberScrollState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(16.dp)
            .padding(bottom = 60.dp)
    ) {
        Text(
            text = "Einstellungen",
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            modifier = Modifier.padding(bottom = 16.dp)
        )

        // ==========================================
        // 1. Musikordner & Mediathek
        // ==========================================
        Text(
            text = "MUSIKORDNER & MEDIATHEK",
            color = SynapsePrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(vertical = 8.dp)
        )

        SettingToggleItem(
            icon = Icons.Default.Folder,
            title = "Nur ausgewählte Ordner scannen",
            subtitle = if (isFilterByFolderEnabled) "Aktiv – nur Dateien aus den gewählten Ordnern werden angezeigt"
            else "Inaktiv – durchsucht alle Mediendateien auf dem Gerät",
            checked = isFilterByFolderEnabled,
            onCheckedChange = onToggleFilterByFolder
        )

        Spacer(modifier = Modifier.height(8.dp))

        Button(
            onClick = { folderPickerLauncher.launch(null) },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = SynapsePrimary),
            shape = RoundedCornerShape(12.dp)
        ) {
            Icon(
                imageVector = Icons.Default.CreateNewFolder,
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Musikordner hinzufügen…",
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (selectedFolders.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                selectedFolders.forEach { folder ->
                    FolderItemRow(
                        folder = folder,
                        onRemove = { onRemoveFolder(folder) }
                    )
                }
            }
        } else {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = SynapseSurfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = null,
                        tint = Color.Gray,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Noch keine Ordner hinzugefügt. Die Mediathek scannt aktuell standardmäßig den gesamten Gerätespeicher.",
                        fontSize = 12.sp,
                        color = Color.Gray,
                        lineHeight = 16.sp
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        OutlinedButton(
            onClick = onRescanLibrary,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
        ) {
            Icon(
                imageVector = Icons.Default.Refresh,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Mediathek jetzt neu einlesen")
        }

        Spacer(modifier = Modifier.height(24.dp))

        // ==========================================
        // 2. Audio & Hi-Res Ausgabe
        // ==========================================
        Text(
            text = "AUDIO & HI-RES AUSGABE",
            color = SynapsePrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(vertical = 8.dp)
        )

        SettingToggleItem(
            icon = Icons.Default.GraphicEq,
            title = "Bit-Perfect & Float Output",
            subtitle = "Umgeht Android-Resampling bei USB-DACs für 24/32-Bit Hi-Res",
            checked = bitPerfectEnabled,
            onCheckedChange = { bitPerfectEnabled = it }
        )

        SettingToggleItem(
            icon = Icons.Default.Headphones,
            title = "Auto-Pause bei Trennung",
            subtitle = "Pausiert Wiedergabe sofort beim Abziehen von Klinke oder Bluetooth-Trennung",
            checked = pauseOnUnplug,
            onCheckedChange = { pauseOnUnplug = it }
        )

        SettingToggleItem(
            icon = Icons.Default.Bolt,
            title = "Hardware Audio Offload",
            subtitle = "Nutzt dedizierten Audio-DSP zur Reduzierung des Akkuverbrauchs",
            checked = highResOffload,
            onCheckedChange = { highResOffload = it }
        )

        Spacer(modifier = Modifier.height(24.dp))

        // ==========================================
        // 3. Equalizer & Klangregelung
        // ==========================================
        Text(
            text = "EQUALIZER & KLANGREGELUNG",
            color = SynapsePrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(vertical = 8.dp)
        )

        SettingToggleItem(
            icon = Icons.Default.Equalizer,
            title = "Equalizer aktivieren",
            subtitle = if (equalizerEnabled) "Hardware DSP Klangregelung aktiv" else "Deaktiviert – unveränderter Klang",
            checked = equalizerEnabled,
            onCheckedChange = onEqualizerToggle
        )

        AnimatedVisibility(visible = equalizerEnabled) {
            Column(modifier = Modifier.padding(top = 8.dp)) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SynapseSurfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Presets",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White
                            )

                            TextButton(
                                onClick = onEqualizerReset,
                                colors = ButtonDefaults.textButtonColors(contentColor = SynapsePrimary)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Tune,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Zurücksetzen", fontSize = 12.sp)
                            }
                        }

                        if (equalizerPresets.isNotEmpty()) {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(vertical = 8.dp)
                            ) {
                                itemsIndexed(equalizerPresets) { index, presetName ->
                                    Surface(
                                        shape = RoundedCornerShape(18.dp),
                                        color = if (selectedPresetIndex == index) SynapsePrimary else Color(0xFF2C2C3C),
                                        contentColor = if (selectedPresetIndex == index) Color.Black else Color.White,
                                        modifier = Modifier.clickable { onEqualizerPresetSelect(index) }
                                    ) {
                                        Text(
                                            text = presetName,
                                            fontSize = 12.sp,
                                            fontWeight = if (selectedPresetIndex == index) FontWeight.Bold else FontWeight.Medium,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Text(
                            text = "Frequenzbänder (dB)",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.Gray,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )

                        equalizerBands.forEachIndexed { bandIndex, gainDb ->
                            val label = equalizerLabels.getOrElse(bandIndex) { "Band ${bandIndex + 1}" }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 13.sp,
                                    color = Color.White,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.width(70.dp)
                                )

                                Slider(
                                    value = gainDb,
                                    onValueChange = { newGain ->
                                        onEqualizerBandChange(bandIndex, newGain)
                                    },
                                    valueRange = -15f..15f,
                                    steps = 60,
                                    modifier = Modifier.weight(1f),
                                    colors = SliderDefaults.colors(
                                        thumbColor = SynapsePrimary,
                                        activeTrackColor = SynapsePrimary,
                                        inactiveTrackColor = Color(0xFF3C3C4C)
                                    )
                                )

                                Text(
                                    text = String.format(Locale.US, "%+.1f dB", gainDb),
                                    fontSize = 12.sp,
                                    color = if (gainDb != 0f) SynapsePrimary else Color.Gray,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .width(60.dp)
                                        .padding(start = 8.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // ==========================================
        // 4. Über die App
        // ==========================================
        Text(
            text = "ÜBER DIE APP",
            color = SynapsePrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(vertical = 8.dp)
        )

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = SynapseSurfaceVariant,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Synapse Music",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Version 1.0.1 (Open Source)",
                    fontSize = 13.sp,
                    color = Color.Gray
                )
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = Color(0xFF2C2C3C))
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Entwickler",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White
                        )
                        Text(
                            text = "CHFDev (Christian Franke)",
                            fontSize = 13.sp,
                            color = SynapsePrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.Code,
                        contentDescription = null,
                        tint = SynapsePrimary
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = Color(0xFF2C2C3C))
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Lizenz",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White
                        )
                        Text(
                            text = "GNU General Public License v3.0 (GPL-3.0)",
                            fontSize = 13.sp,
                            color = Color.Gray
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.VerifiedUser,
                        contentDescription = null,
                        tint = Color.LightGray
                    )
                }
            }
        }
    }
}

@Composable
fun SettingToggleItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = SynapseSurfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clickable { onCheckedChange(!checked) }
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = SynapsePrimary,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    color = Color.Gray
                )
            }
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = SynapsePrimary,
                    checkedTrackColor = SynapsePrimary.copy(alpha = 0.5f)
                )
            )
        }
    }
}
