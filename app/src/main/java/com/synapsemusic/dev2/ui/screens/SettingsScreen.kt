package com.synapsemusic.dev2.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.synapsemusic.dev2.data.preferences.WidgetBackground
import com.synapsemusic.dev2.data.preferences.WidgetTextStyle
import com.synapsemusic.dev2.model.MusicFolder
import com.synapsemusic.dev2.model.ParametricEqBand
import com.synapsemusic.dev2.model.ParametricEqConfig
import com.synapsemusic.dev2.model.ToneEqConfig
import com.synapsemusic.dev2.ui.components.FolderItemRow
import com.synapsemusic.dev2.ui.components.ParametricEqPanel
import com.synapsemusic.dev2.ui.components.ToneControlPanel
import com.synapsemusic.dev2.ui.theme.AppColorTheme
import com.synapsemusic.dev2.ui.theme.AppThemeMode
import com.synapsemusic.dev2.ui.theme.LocalSynapseThemeStyle
import com.synapsemusic.dev2.ui.theme.SynapsePrimary
import com.synapsemusic.dev2.ui.theme.SynapseSurfaceVariant
import com.synapsemusic.dev2.ui.theme.synapseGlassBorder
import com.synapsemusic.dev2.ui.theme.synapseGlassDividerColor

@Composable
fun SettingsScreen(
    selectedFolders: List<MusicFolder> = emptyList(),
    isFilterByFolderEnabled: Boolean = false,
    onAddFolderUri: (Uri) -> Unit = {},
    onRemoveFolder: (MusicFolder) -> Unit = {},
    onToggleFilterByFolder: (Boolean) -> Unit = {},
    onRescanLibrary: () -> Unit = {},
    isAutoFetchMetadataEnabled: Boolean = true,
    autoFetchProgress: String? = null,
    colorTheme: AppColorTheme = AppColorTheme.PURPLE,
    themeMode: AppThemeMode = AppThemeMode.DARK,
    onColorThemeSelect: (AppColorTheme) -> Unit = {},
    onThemeModeSelect: (AppThemeMode) -> Unit = {},
    onToggleAutoFetchMetadata: (Boolean) -> Unit = {},
    onFetchAllMetadata: () -> Unit = {},
    parametricEqConfig: ParametricEqConfig = ParametricEqConfig(),
    onEqualizerToggle: (Boolean) -> Unit = {},
    onEqualizerPreAmpChange: (Float) -> Unit = {},
    onEqualizerAutoPreAmp: () -> Unit = {},
    onEqualizerBandUpdate: (ParametricEqBand) -> Unit = {},
    onEqualizerPresetSelect: (Int) -> Unit = {},
    onEqualizerReset: () -> Unit = {},
    toneEqConfig: ToneEqConfig = ToneEqConfig(),
    onToneToggle: (Boolean) -> Unit = {},
    onVolumeChange: (Float) -> Unit = {},
    onBassChange: (Float) -> Unit = {},
    onTrebleChange: (Float) -> Unit = {},
    onGraphicBandChange: (Int, Float) -> Unit = { _, _ -> },
    onGraphicPresetSelect: (Int) -> Unit = {},
    onToneReset: () -> Unit = {},
    bitPerfectEnabled: Boolean = true,
    pauseOnUnplug: Boolean = true,
    highResOffload: Boolean = false,
    onBitPerfectToggle: (Boolean) -> Unit = {},
    onPauseOnUnplugToggle: (Boolean) -> Unit = {},
    onHighResOffloadToggle: (Boolean) -> Unit = {},
    onCheckForUpdate: () -> Unit = {},
    widgetBackground: WidgetBackground = WidgetBackground.OPAQUE,
    widgetTextStyle: WidgetTextStyle = WidgetTextStyle.LIGHT_TEXT,
    onWidgetBackgroundSelect: (WidgetBackground) -> Unit = {},
    onWidgetTextStyleSelect: (WidgetTextStyle) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val appVersionName = remember(context) {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: "1.0.12"
    }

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
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(bottom = 16.dp)
        )

        // ==========================================
        // 1. Darstellung
        // ==========================================
        SettingsCategoryHeader(title = "DARSTELLUNG")

        val themeStyle = LocalSynapseThemeStyle.current

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = SynapseSurfaceVariant,
            border = synapseGlassBorder(),
            tonalElevation = if (themeStyle.isGlass) 0.dp else 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    text = "Darstellungsmodus",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(8.dp))

                val standardModes = listOf(AppThemeMode.DARK, AppThemeMode.LIGHT, AppThemeMode.SYSTEM)
                val glassModes = listOf(AppThemeMode.DARK_GLASS, AppThemeMode.LIGHT_GLASS)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    standardModes.forEach { mode ->
                        val isSelected = themeMode == mode
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSelected) SynapsePrimary else MaterialTheme.colorScheme.surface,
                            contentColor = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            border = synapseGlassBorder(isSelected = isSelected),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onThemeModeSelect(mode) }
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = mode.title,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    glassModes.forEach { mode ->
                        val isSelected = themeMode == mode
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSelected) SynapsePrimary else MaterialTheme.colorScheme.surface,
                            contentColor = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            border = synapseGlassBorder(isSelected = isSelected),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onThemeModeSelect(mode) }
                        ) {
                            Row(
                                modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = mode.title,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Akzentfarbe & Thema",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${AppColorTheme.entries.size} Themes",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))

                LazyHorizontalGrid(
                    rows = GridCells.Fixed(2),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(138.dp)
                ) {
                    items(AppColorTheme.entries) { theme ->
                        val isSelected = colorTheme == theme
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) theme.primary.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surface,
                            border = if (isSelected) BorderStroke(2.dp, theme.primary) else synapseGlassBorder(),
                            modifier = Modifier
                                .width(114.dp)
                                .clickable { onColorThemeSelect(theme) }
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 8.dp, vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(18.dp)
                                            .background(theme.primary, CircleShape)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(14.dp)
                                            .background(theme.secondary, CircleShape)
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = theme.title,
                                    fontSize = 11.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // ==========================================
        // 2. Mediathek & Musikordner
        // ==========================================
        SettingsCategoryHeader(title = "MEDIATHEK & MUSIKORDNER")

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
                border = synapseGlassBorder(),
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
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onBackground)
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

        // Untergruppe: Online-Metadaten (gehört zur Mediathek)
        Text(
            text = "Online-Metadaten & Cover-Art",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(top = 16.dp, bottom = 8.dp)
        )

        SettingToggleItem(
            icon = Icons.Default.CloudDownload,
            title = "Automatische Meta-Suche",
            subtitle = "Sucht beim Einlesen automatisch auf MusicBrainz & Cover Art Archive nach fehlenden Album-Covern",
            checked = isAutoFetchMetadataEnabled,
            onCheckedChange = onToggleAutoFetchMetadata
        )

        Spacer(modifier = Modifier.height(8.dp))

        if (autoFetchProgress != null) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = SynapseSurfaceVariant,
                border = synapseGlassBorder(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = SynapsePrimary,
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = autoFetchProgress,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        } else {
            OutlinedButton(
                onClick = onFetchAllMetadata,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onBackground)
            ) {
                Icon(
                    imageVector = Icons.Default.ImageSearch,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Album-Infos & Cover jetzt online suchen")
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // ==========================================
        // 3. Wiedergabe & Audio
        // ==========================================
        SettingsCategoryHeader(title = "WIEDERGABE & AUDIO")

        SettingsGroupCard {
            SettingsToggleRow(
                icon = Icons.Default.Headphones,
                title = "Auto-Pause bei Trennung",
                subtitle = "Pausiert Wiedergabe sofort beim Abziehen von Klinke oder Bluetooth-Trennung",
                checked = pauseOnUnplug,
                onCheckedChange = onPauseOnUnplugToggle
            )
            HorizontalDivider(color = synapseGlassDividerColor(), modifier = Modifier.padding(horizontal = 14.dp))
            SettingsToggleRow(
                icon = Icons.Default.GraphicEq,
                title = "Bit-Perfect & Float Output",
                subtitle = "Umgeht Android-Resampling bei USB-DACs für 24/32-Bit Hi-Res",
                checked = bitPerfectEnabled,
                onCheckedChange = onBitPerfectToggle
            )
            HorizontalDivider(color = synapseGlassDividerColor(), modifier = Modifier.padding(horizontal = 14.dp))
            SettingsToggleRow(
                icon = Icons.Default.Bolt,
                title = "Hardware Audio Offload",
                subtitle = "Nutzt dedizierten Audio-DSP zur Reduzierung des Akkuverbrauchs",
                checked = highResOffload,
                onCheckedChange = onHighResOffloadToggle
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        // ==========================================
        // 4. Klang & Equalizer
        // ==========================================
        SettingsCategoryHeader(title = "KLANG & EQUALIZER")

        ParametricEqPanel(
            config = parametricEqConfig,
            onToggleEnabled = onEqualizerToggle,
            onPreAmpChange = onEqualizerPreAmpChange,
            onAutoPreAmp = onEqualizerAutoPreAmp,
            onBandUpdate = onEqualizerBandUpdate,
            onPresetSelect = onEqualizerPresetSelect,
            onReset = onEqualizerReset
        )

        Spacer(modifier = Modifier.height(12.dp))

        ToneControlPanel(
            config = toneEqConfig,
            onToggleEnabled = onToneToggle,
            onVolumeChange = onVolumeChange,
            onBassChange = onBassChange,
            onTrebleChange = onTrebleChange,
            onGraphicBandChange = onGraphicBandChange,
            onGraphicPresetSelect = onGraphicPresetSelect,
            onReset = onToneReset
        )

        Spacer(modifier = Modifier.height(24.dp))

        // ==========================================
        // 5. Widgets
        // ==========================================
        SettingsCategoryHeader(title = "WIDGETS")

        Text(
            text = "Standard-Design der Homescreen-Widgets (Miniplayer 4x1, 4x2 und 2x2). Beim Platzieren kann jedes Widget einzeln abweichen.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp,
            modifier = Modifier.padding(bottom = 8.dp)
        )

        Text(
            text = "Hintergrund",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(bottom = 4.dp)
        )

        SettingsGroupCard {
            WidgetThemeOption(
                icon = Icons.Default.WebAsset,
                title = "Deckend",
                subtitle = "Solider dunkler Hintergrund (Standard)",
                selected = widgetBackground == WidgetBackground.OPAQUE,
                onSelect = { onWidgetBackgroundSelect(WidgetBackground.OPAQUE) }
            )
            HorizontalDivider(color = synapseGlassDividerColor(), modifier = Modifier.padding(horizontal = 14.dp))
            WidgetThemeOption(
                icon = Icons.Default.Opacity,
                title = "Halbtransparent",
                subtitle = "Transluzenter Hintergrund, Homescreen scheint durch",
                selected = widgetBackground == WidgetBackground.SEMI_TRANSPARENT,
                onSelect = { onWidgetBackgroundSelect(WidgetBackground.SEMI_TRANSPARENT) }
            )
            HorizontalDivider(color = synapseGlassDividerColor(), modifier = Modifier.padding(horizontal = 14.dp))
            WidgetThemeOption(
                icon = Icons.Default.Texture,
                title = "Transparent",
                subtitle = "Kein Hintergrund — nur Cover, Titel und Steuerung",
                selected = widgetBackground == WidgetBackground.TRANSPARENT,
                onSelect = { onWidgetBackgroundSelect(WidgetBackground.TRANSPARENT) }
            )
            HorizontalDivider(color = synapseGlassDividerColor(), modifier = Modifier.padding(horizontal = 14.dp))
            WidgetThemeOption(
                icon = Icons.Default.LightMode,
                title = "Hell",
                subtitle = "Heller, halbtransparenter Hintergrund — gut auf hellen Homescreens",
                selected = widgetBackground == WidgetBackground.LIGHT,
                onSelect = { onWidgetBackgroundSelect(WidgetBackground.LIGHT) }
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = "Textfarbe",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(bottom = 4.dp)
        )

        SettingsGroupCard {
            WidgetThemeOption(
                icon = Icons.Default.TextFields,
                title = "Hell (weiß)",
                subtitle = "Standard — gut auf dunklen Hintergründen",
                selected = widgetTextStyle == WidgetTextStyle.LIGHT_TEXT,
                onSelect = { onWidgetTextStyleSelect(WidgetTextStyle.LIGHT_TEXT) }
            )
            HorizontalDivider(color = synapseGlassDividerColor(), modifier = Modifier.padding(horizontal = 14.dp))
            WidgetThemeOption(
                icon = Icons.Default.FormatColorText,
                title = "Dunkel",
                subtitle = "Dunkle Schrift — gut auf hellen/transparenten Hintergründen",
                selected = widgetTextStyle == WidgetTextStyle.DARK_TEXT,
                onSelect = { onWidgetTextStyleSelect(WidgetTextStyle.DARK_TEXT) }
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        // ==========================================
        // 6. Über die App
        // ==========================================
        SettingsCategoryHeader(title = "ÜBER DIE APP")

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = SynapseSurfaceVariant,
            border = synapseGlassBorder(),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Synapse Music",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Version $appVersionName (Open Source)",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onCheckForUpdate,
                    modifier = Modifier.fillMaxWidth(),
                    border = synapseGlassBorder()
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Nach Updates suchen")
                }
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = synapseGlassDividerColor())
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
                            color = MaterialTheme.colorScheme.onSurface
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
                HorizontalDivider(color = synapseGlassDividerColor())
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
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "GNU General Public License v3.0 (GPL-3.0)",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.VerifiedUser,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = synapseGlassDividerColor())
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Danksagung",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Danke an Adrian Schwarz für Alpha & Beta Tests",
                            fontSize = 13.sp,
                            color = SynapsePrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.Favorite,
                        contentDescription = null,
                        tint = SynapsePrimary
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsCategoryHeader(title: String) {
    Text(
        text = title,
        color = SynapsePrimary,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(vertical = 8.dp)
    )
}

@Composable
private fun SettingsGroupCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = SynapseSurfaceVariant,
        border = synapseGlassBorder(),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(vertical = 4.dp), content = content)
    }
}

@Composable
private fun WidgetThemeOption(
    icon: ImageVector,
    title: String,
    subtitle: String,
    selected: Boolean,
    onSelect: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) SynapsePrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(24.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            )
        }
        if (selected) {
            Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = null,
                tint = SynapsePrimary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun SettingsToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 10.dp),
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
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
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
        border = synapseGlassBorder(),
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
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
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
