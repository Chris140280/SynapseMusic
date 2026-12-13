package com.synapsemusic.dev2.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import coil.compose.AsyncImage
import com.synapsemusic.dev2.model.AudioRoute
import com.synapsemusic.dev2.model.ParametricEqBand
import com.synapsemusic.dev2.model.ParametricEqConfig
import com.synapsemusic.dev2.model.ToneEqConfig
import com.synapsemusic.dev2.model.Track
import com.synapsemusic.dev2.ui.components.AudioInfoSheet
import com.synapsemusic.dev2.ui.components.AudioRouteChip
import com.synapsemusic.dev2.ui.components.HiResBadge
import com.synapsemusic.dev2.ui.components.ParametricEqPanel
import com.synapsemusic.dev2.ui.components.ToneControlPanel
import com.synapsemusic.dev2.ui.components.VinylTurntableView
import com.synapsemusic.dev2.ui.theme.SynapseAmbientBackground
import com.synapsemusic.dev2.ui.theme.SynapseHiResGold
import com.synapsemusic.dev2.ui.theme.SynapsePrimary
import com.synapsemusic.dev2.ui.theme.SynapseSurfaceVariant
import com.synapsemusic.dev2.ui.theme.synapseGlassBorder
import com.synapsemusic.dev2.ui.theme.synapseSheetContainerColor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingScreen(
    track: Track?,
    isPlaying: Boolean,
    isBuffering: Boolean = false,
    liveStreamTitle: String? = null,
    isCurrentRadioFavorite: Boolean = false,
    onToggleCurrentRadioFavorite: (() -> Unit)? = null,
    currentPositionMs: Long,
    durationMs: Long,
    currentRoute: AudioRoute,
    parametricEqConfig: ParametricEqConfig = ParametricEqConfig(),
    onEqualizerToggle: (Boolean) -> Unit = {},
    onEqualizerPreAmpChange: (Float) -> Unit = {},
    onEqualizerAutoPreAmp: () -> Unit = {},
    modifier: Modifier = Modifier,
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
    shuffleEnabled: Boolean = false,
    repeatMode: Int = androidx.media3.common.Player.REPEAT_MODE_OFF,
    queueTracks: List<Track> = emptyList(),
    currentQueueIndex: Int = 0,
    sleepTimerRemainingMs: Long? = null,
    onSetSleepTimerMinutes: (Int?) -> Unit = {},
    onShuffleToggle: () -> Unit = {},
    onRepeatCycle: () -> Unit = {},
    onQueueItemClick: (Int) -> Unit = {},
    onQueueItemRemove: (Int) -> Unit = {},
    onPlayPauseClick: () -> Unit,
    onNextClick: () -> Unit,
    onPrevClick: () -> Unit,
    onSeek: (Long) -> Unit,
    onClose: () -> Unit,
) {
    if (track == null) return

    var showTurntable by remember { mutableStateOf(false) }
    var showAudioInfoSheet by remember { mutableStateOf(false) }
    var showEqSheet by remember { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var showSleepTimerDialog by remember { mutableStateOf(false) }
    var imageFailed by remember(track.albumArtUri) { mutableStateOf(false) }

    SynapseAmbientBackground(
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Header bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = "Schließen",
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(32.dp)
                    )
                }
                Text(
                    text = if (track.isRadio) "Online Radio" else "Aktuelle Wiedergabe",
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if ((track.isRadio && onToggleCurrentRadioFavorite != null)) {
                        IconButton(onClick = onToggleCurrentRadioFavorite) {
                            Icon(
                                imageVector = if (isCurrentRadioFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                                contentDescription = if (isCurrentRadioFavorite) "Aus Favoriten entfernen" else "Als Favorit speichern",
                                tint = if (isCurrentRadioFavorite) SynapseHiResGold else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                            )
                        }
                    }
                    IconButton(onClick = { showEqSheet = true }) {
                        Icon(
                            imageVector = Icons.Default.Equalizer,
                            contentDescription = "Equalizer & Klangregelung",
                            tint = if (parametricEqConfig.enabled || toneEqConfig.enabled) SynapsePrimary else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                        )
                    }
                    IconButton(onClick = { showSleepTimerDialog = true }) {
                        Icon(
                            imageVector = Icons.Default.Bedtime,
                            contentDescription = "Sleep-Timer",
                            tint = if (sleepTimerRemainingMs != null) SynapsePrimary else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                        )
                    }
                    IconButton(
                        onClick = { showQueueSheet = true },
                        enabled = queueTracks.isNotEmpty()
                    ) {
                        Icon(
                            imageVector = Icons.Default.QueueMusic,
                            contentDescription = "Warteschlange",
                            tint = if (queueTracks.isNotEmpty()) MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f) else Color.DarkGray
                        )
                    }
                    IconButton(onClick = { showAudioInfoSheet = true }) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = "Audio-Informationen",
                            tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Album / Station Artwork <-> Turntable Toggle on Click
            AnimatedContent(
                targetState = showTurntable,
                transitionSpec = {
                    (fadeIn() + scaleIn(initialScale = 0.94f)) togetherWith
                        (fadeOut() + scaleOut(targetScale = 0.94f))
                },
                label = "artwork_turntable_toggle"
            ) { turntableVisible ->
                if (turntableVisible) {
                    VinylTurntableView(
                        albumArtUri = track.albumArtUri,
                        isPlaying = isPlaying,
                        onClick = { showTurntable = false },
                        modifier = Modifier.size(280.dp),
                        isRadio = track.isRadio
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(280.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(SynapseSurfaceVariant)
                            .clickable { showTurntable = true },
                        contentAlignment = Alignment.Center
                    ) {
                        if (track.albumArtUri != null && !imageFailed) {
                            AsyncImage(
                                model = track.albumArtUri,
                                contentDescription = "Albumcover, tippen für Plattenspieler-Ansicht",
                                contentScale = ContentScale.Crop,
                                onError = { imageFailed = true },
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                imageVector = if (track.isRadio) Icons.Default.Radio else Icons.Default.MusicNote,
                                contentDescription = "Albumcover, tippen für Plattenspieler-Ansicht",
                                tint = SynapsePrimary,
                                modifier = Modifier.size(96.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Track Title & Artist
            Text(
                text = track.title,
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = if (track.isRadio && !liveStreamTitle.isNullOrBlank()) {
                    "♪ $liveStreamTitle"
                } else {
                    "${track.artist} — ${track.album}"
                },
                color = if (track.isRadio && !liveStreamTitle.isNullOrBlank()) SynapsePrimary else Color.Gray,
                fontSize = 15.sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Hi-Res Badge & Active Audio Route (Clickable to open Audio Details)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.clickable { showAudioInfoSheet = true }
            ) {
                HiResBadge(quality = track.quality, detailed = true)
                Spacer(modifier = Modifier.width(10.dp))
                AudioRouteChip(route = currentRoute)
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Compact Audio Technical Specification Strip
            Surface(
                onClick = { showAudioInfoSheet = true },
                shape = RoundedCornerShape(20.dp),
                color = SynapseSurfaceVariant,
                border = synapseGlassBorder()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = "Audio-Informationen",
                        tint = SynapsePrimary,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    val specText = if (track.isRadio) {
                        "LIVE STREAM • ${track.quality.format} • ${track.quality.bitrateKbps} kbps"
                    } else {
                        "${track.quality.format} • ${formatSampleRate(track.quality.sampleRate)}${if (track.quality.bitDepth > 0) " / ${track.quality.bitDepth}-Bit" else ""} • ${formatFileSizeShort(track.sizeBytes)}"
                    }
                    Text(
                        text = specText,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            if (showAudioInfoSheet) {
                AudioInfoSheet(
                    track = track,
                    currentRoute = currentRoute,
                    onDismiss = { showAudioInfoSheet = false }
                )
            }

            if (showEqSheet) {
                ModalBottomSheet(
                    onDismissRequest = { showEqSheet = false },
                    containerColor = synapseSheetContainerColor()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp)
                            .padding(bottom = 28.dp)
                    ) {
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
                    }
                }
            }

            if (showQueueSheet) {
                ModalBottomSheet(
                    onDismissRequest = { showQueueSheet = false },
                    containerColor = synapseSheetContainerColor()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .padding(bottom = 28.dp)
                    ) {
                        Text(
                            text = "Warteschlange (${queueTracks.size})",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(bottom = 10.dp)
                        )
                        androidx.compose.foundation.lazy.LazyColumn(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            itemsIndexed(queueTracks) { index, item ->
                                val isCurrent = index == currentQueueIndex
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isCurrent) SynapsePrimary.copy(alpha = 0.18f) else SynapseSurfaceVariant,
                                    border = synapseGlassBorder(isSelected = isCurrent),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onQueueItemClick(index) }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (isCurrent) {
                                            Icon(
                                                imageVector = Icons.Default.GraphicEq,
                                                contentDescription = null,
                                                tint = SynapsePrimary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = item.title,
                                                fontSize = 14.sp,
                                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = item.artist,
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        IconButton(
                                            onClick = { onQueueItemRemove(index) },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = "Aus Warteschlange entfernen",
                                                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (showSleepTimerDialog) {
                AlertDialog(
                    onDismissRequest = { showSleepTimerDialog = false },
                    containerColor = synapseSheetContainerColor(),
                    title = {
                        Text(
                            text = "Sleep-Timer",
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (sleepTimerRemainingMs != null) {
                                Text(
                                    text = "Aktiv – stoppt in ${formatTime(sleepTimerRemainingMs)}",
                                    fontSize = 13.sp,
                                    color = SynapsePrimary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            listOf(15, 30, 45, 60).forEach { mins ->
                                TextButton(
                                    onClick = {
                                        onSetSleepTimerMinutes(mins)
                                        showSleepTimerDialog = false
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("$mins Minuten", color = MaterialTheme.colorScheme.onSurface)
                                }
                            }
                            TextButton(
                                onClick = {
                                    onSetSleepTimerMinutes(null)
                                    showSleepTimerDialog = false
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Timer deaktivieren", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    },
                    confirmButton = {}
                )
            }

            Spacer(modifier = Modifier.weight(1f))

            if (track.isRadio) {
                // Live Radio Stream Status Bar instead of Seekbar
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = SynapseSurfaceVariant,
                    border = synapseGlassBorder(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        if (isBuffering) {
                            CircularProgressIndicator(
                                color = SynapsePrimary,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Stream wird gepuffert...",
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(if (isPlaying) Color(0xFFEF4444) else Color.Gray)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isPlaying) "LIVE RADIO" else "PAUSIERT",
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp
                            )
                        }
                    }
                }
            } else {
                // Seekbar for local tracks
                var sliderPosition by remember(currentPositionMs) { mutableFloatStateOf(currentPositionMs.toFloat()) }
                var isUserSeeking by remember { mutableStateOf(false) }

                val displayPosition = if (isUserSeeking) sliderPosition.toLong() else currentPositionMs
                val progressMax = if (durationMs > 0) durationMs.toFloat() else 1f

                Slider(
                    value = if (isUserSeeking) sliderPosition else currentPositionMs.toFloat().coerceIn(0f, progressMax),
                    onValueChange = {
                        isUserSeeking = true
                        sliderPosition = it
                    },
                    onValueChangeFinished = {
                        isUserSeeking = false
                        onSeek(sliderPosition.toLong())
                    },
                    valueRange = 0f..progressMax,
                    colors = SliderDefaults.colors(
                        thumbColor = SynapsePrimary,
                        activeTrackColor = SynapsePrimary,
                        inactiveTrackColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.2f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = formatTime(displayPosition),
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f),
                        fontSize = 12.sp
                    )
                    Text(
                        text = formatTime(durationMs),
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f),
                        fontSize = 12.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Playback Controls
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                IconButton(
                    onClick = onShuffleToggle,
                    enabled = !track.isRadio
                ) {
                    Icon(
                        Icons.Default.Shuffle,
                        contentDescription = "Zufällige Wiedergabe",
                        tint = if (!track.isRadio && shuffleEnabled) SynapsePrimary else if (track.isRadio) Color.DarkGray else Color.Gray
                    )
                }

                IconButton(
                    onClick = onPrevClick,
                    modifier = Modifier.size(52.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.SkipPrevious,
                        contentDescription = "Vorheriger",
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(36.dp)
                    )
                }

                FilledIconButton(
                    onClick = onPlayPauseClick,
                    modifier = Modifier.size(72.dp),
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = SynapsePrimary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        modifier = Modifier.size(40.dp)
                    )
                }

                IconButton(
                    onClick = onNextClick,
                    modifier = Modifier.size(52.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.SkipNext,
                        contentDescription = "Nächster",
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(36.dp)
                    )
                }

                IconButton(
                    onClick = onRepeatCycle,
                    enabled = !track.isRadio
                ) {
                    Icon(
                        imageVector = if (repeatMode == androidx.media3.common.Player.REPEAT_MODE_ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                        contentDescription = "Wiederholen",
                        tint = if (!track.isRadio && repeatMode != androidx.media3.common.Player.REPEAT_MODE_OFF) SynapsePrimary else if (track.isRadio) Color.DarkGray else Color.Gray
                    )
                }
            }
        }
    }
}

private fun formatTime(ms: Long): String {
    val totalSeconds = (ms / 1000).coerceAtLeast(0)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%d:%02d".format(minutes, seconds)
}

private fun formatSampleRate(sampleRateHz: Int): String {
    val khz = sampleRateHz / 1000.0
    return if ((khz % 1.0) == 0.0) "${khz.toInt()} kHz" else "%.1f kHz".format(khz)
}

private fun formatFileSizeShort(bytes: Long): String {
    if (bytes <= 0) return "Audio"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1000.0) {
        "%.2f GB".format(mb / 1024.0)
    } else {
        "%.1f MB".format(mb)
    }
}
