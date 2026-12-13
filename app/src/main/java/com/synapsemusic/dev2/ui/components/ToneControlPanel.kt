package com.synapsemusic.dev2.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.synapsemusic.dev2.model.ToneEqConfig
import com.synapsemusic.dev2.model.ToneEqDefaults
import com.synapsemusic.dev2.ui.theme.SynapsePrimary
import com.synapsemusic.dev2.ui.theme.SynapseSecondary
import com.synapsemusic.dev2.ui.theme.SynapseSurface
import com.synapsemusic.dev2.ui.theme.SynapseSurfaceVariant
import com.synapsemusic.dev2.ui.theme.synapseGlassBorder
import com.synapsemusic.dev2.ui.theme.synapseGlassDividerColor
import java.util.Locale

@Composable
fun ToneControlPanel(
    config: ToneEqConfig,
    onToggleEnabled: (Boolean) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onBassChange: (Float) -> Unit,
    onTrebleChange: (Float) -> Unit,
    onGraphicBandChange: (Int, Float) -> Unit,
    onGraphicPresetSelect: (Int) -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        // Master Toggle Card
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = SynapseSurfaceVariant,
            border = synapseGlassBorder(),
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onToggleEnabled(!config.enabled) }
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Tune,
                    contentDescription = null,
                    tint = SynapsePrimary,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Lautstärke, Bass, Höhen & grafischer EQ",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (config.enabled) {
                            "10-Band grafischer Equalizer inkl. Klangregelung aktiv"
                        } else {
                            "Deaktiviert – unveränderter Klang"
                        },
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = config.enabled,
                    onCheckedChange = onToggleEnabled,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = SynapsePrimary,
                        checkedTrackColor = SynapsePrimary.copy(alpha = 0.5f)
                    )
                )
            }
        }

        AnimatedVisibility(visible = config.enabled) {
            Column(modifier = Modifier.padding(top = 10.dp)) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = SynapseSurfaceVariant,
                    border = synapseGlassBorder(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        ToneSliderRow(
                            label = "Lautstärke",
                            value = config.volumeDb,
                            valueRange = ToneEqDefaults.MIN_VOLUME_DB..ToneEqDefaults.MAX_VOLUME_DB,
                            displayValue = ToneEqDefaults.formatVolume(config.volumeDb),
                            accentColor = SynapseSecondary,
                            onValueChange = { onVolumeChange((it * 2f).toInt() / 2f) }
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        ToneSliderRow(
                            label = "Bass",
                            value = config.bassDb,
                            valueRange = ToneEqDefaults.MIN_GAIN_DB..ToneEqDefaults.MAX_GAIN_DB,
                            displayValue = String.format(Locale.US, "%+.1f dB", config.bassDb),
                            accentColor = Color(0xFFFF6B6B),
                            onValueChange = { onBassChange((it * 2f).toInt() / 2f) }
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        ToneSliderRow(
                            label = "Höhen (Treble)",
                            value = config.trebleDb,
                            valueRange = ToneEqDefaults.MIN_GAIN_DB..ToneEqDefaults.MAX_GAIN_DB,
                            displayValue = String.format(Locale.US, "%+.1f dB", config.trebleDb),
                            accentColor = Color(0xFF38BDF8),
                            onValueChange = { onTrebleChange((it * 2f).toInt() / 2f) }
                        )

                        Spacer(modifier = Modifier.height(12.dp))
                        HorizontalDivider(color = synapseGlassDividerColor())
                        Spacer(modifier = Modifier.height(10.dp))

                        // Grafischer EQ Header & Reset
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Grafischer 10-Band EQ",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            TextButton(
                                onClick = onReset,
                                colors = ButtonDefaults.textButtonColors(contentColor = SynapsePrimary)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.RestartAlt,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Zurücksetzen", fontSize = 12.sp)
                            }
                        }

                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(vertical = 6.dp)
                        ) {
                            itemsIndexed(ToneEqDefaults.graphicPresets) { index, preset ->
                                val selected = config.graphicPresetIndex == index
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = if (selected) SynapsePrimary else SynapseSurface,
                                    contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                    border = synapseGlassBorder(isSelected = selected),
                                    modifier = Modifier.clickable { onGraphicPresetSelect(index) }
                                ) {
                                    Text(
                                        text = preset.name,
                                        fontSize = 12.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // 10 vertikale EQ-Slider
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(190.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            ToneEqDefaults.GRAPHIC_BAND_FREQS_HZ.forEachIndexed { idx, freq ->
                                val gain = config.graphicBands.getOrNull(idx) ?: 0f
                                Column(
                                    modifier = Modifier.weight(1f),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = if (gain == 0f) "0" else String.format(Locale.US, "%+d", gain.toInt()),
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (gain != 0f) SynapsePrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    VerticalSlider(
                                        value = gain,
                                        onValueChange = { onGraphicBandChange(idx, (it * 2f).toInt() / 2f) },
                                        valueRange = ToneEqDefaults.MIN_GAIN_DB..ToneEqDefaults.MAX_GAIN_DB,
                                        accentColor = SynapsePrimary,
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxWidth()
                                            .padding(horizontal = 3.dp)
                                    )
                                    Text(
                                        text = ToneEqDefaults.formatBandFrequency(freq),
                                        fontSize = 9.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ToneSliderRow(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    displayValue: String,
    accentColor: Color,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = displayValue,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = if (value != 0f) accentColor else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = accentColor,
                activeTrackColor = accentColor,
                inactiveTrackColor = MaterialTheme.colorScheme.outlineVariant
            ),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun VerticalSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Slider(
        value = value,
        onValueChange = onValueChange,
        valueRange = valueRange,
        colors = SliderDefaults.colors(
            thumbColor = accentColor,
            activeTrackColor = accentColor,
            inactiveTrackColor = MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
            .graphicsLayer { rotationZ = -90f }
            .layout { measurable, constraints ->
                val placeable = measurable.measure(
                    Constraints(
                        minWidth = constraints.minHeight,
                        maxWidth = constraints.maxHeight,
                        minHeight = constraints.minWidth,
                        maxHeight = constraints.maxWidth
                    )
                )
                layout(constraints.maxWidth, constraints.maxHeight) {
                    placeable.place(0, 0)
                }
            }
    )
}
