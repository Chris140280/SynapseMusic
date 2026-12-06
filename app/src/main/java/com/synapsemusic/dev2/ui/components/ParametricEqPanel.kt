package com.synapsemusic.dev2.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.synapsemusic.dev2.model.EqFilterType
import com.synapsemusic.dev2.model.ParametricEqBand
import com.synapsemusic.dev2.model.ParametricEqConfig
import com.synapsemusic.dev2.model.ParametricEqDefaults
import com.synapsemusic.dev2.player.ParametricEqAudioProcessor
import com.synapsemusic.dev2.ui.theme.LocalSynapseThemeStyle
import com.synapsemusic.dev2.ui.theme.SynapsePrimary
import com.synapsemusic.dev2.ui.theme.SynapseSecondary
import com.synapsemusic.dev2.ui.theme.SynapseSurface
import com.synapsemusic.dev2.ui.theme.SynapseSurfaceVariant
import com.synapsemusic.dev2.ui.theme.synapseGlassBorder
import com.synapsemusic.dev2.ui.theme.synapseGlassDividerColor
import java.util.Locale
import kotlin.math.ln
import kotlin.math.pow

private val BAND_COLORS = listOf(
    Color(0xFFFF6B6B),
    Color(0xFFFFD166),
    Color(0xFF06D6A0),
    Color(0xFF38BDF8),
    Color(0xFFC084FC)
)

@Composable
fun ParametricEqPanel(
    config: ParametricEqConfig,
    onToggleEnabled: (Boolean) -> Unit,
    onPreAmpChange: (Float) -> Unit,
    onAutoPreAmp: () -> Unit,
    onBandUpdate: (ParametricEqBand) -> Unit,
    onPresetSelect: (Int) -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedBandIndex by remember { mutableIntStateOf(0) }
    val safeBandIndex = selectedBandIndex.coerceIn(0, (config.bands.size - 1).coerceAtLeast(0))
    val selectedBand = config.bands.getOrNull(safeBandIndex)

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
                    imageVector = Icons.Default.Equalizer,
                    contentDescription = null,
                    tint = SynapsePrimary,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Parametrischer 5-Band EQ",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (config.enabled) {
                            "64-Bit DSP Klangregelung inkl. Pre-Amp aktiv"
                        } else {
                            "Deaktiviert – unveränderter Bit-Perfect Klang"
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
                        // Live Frequency Response Graph
                        EqFrequencyResponseGraph(
                            config = config,
                            selectedBandIndex = safeBandIndex,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        // Pre-Amp Control
                        PreAmpSection(
                            preAmpDb = config.preAmpDb,
                            bands = config.bands,
                            onPreAmpChange = onPreAmpChange,
                            onAutoPreAmp = onAutoPreAmp
                        )

                        Spacer(modifier = Modifier.height(12.dp))
                        HorizontalDivider(color = synapseGlassDividerColor())
                        Spacer(modifier = Modifier.height(10.dp))

                        // Presets Header & Reset
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Presets",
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
                            itemsIndexed(ParametricEqDefaults.presets) { index, preset ->
                                val selected = config.selectedPresetIndex == index
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = if (selected) SynapsePrimary else SynapseSurface,
                                    contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                    border = synapseGlassBorder(isSelected = selected),
                                    modifier = Modifier.clickable { onPresetSelect(index) }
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

                        Spacer(modifier = Modifier.height(12.dp))

                        // 5 Band Selector Chips
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            config.bands.forEachIndexed { idx, band ->
                                val isSelected = idx == safeBandIndex
                                val accentColor = BAND_COLORS[idx % BAND_COLORS.size]
                                BandSelectorChip(
                                    band = band,
                                    accentColor = accentColor,
                                    isSelected = isSelected,
                                    onClick = { selectedBandIndex = idx },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        // Selected Band Parametric Controls
                        if (selectedBand != null) {
                            Spacer(modifier = Modifier.height(14.dp))
                            BandEditorSection(
                                band = selectedBand,
                                accentColor = BAND_COLORS[safeBandIndex % BAND_COLORS.size],
                                onBandUpdate = onBandUpdate
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EqFrequencyResponseGraph(
    config: ParametricEqConfig,
    selectedBandIndex: Int,
    modifier: Modifier = Modifier
) {
    val primaryColor = SynapsePrimary
    val secondaryColor = SynapseSecondary
    val themeStyle = LocalSynapseThemeStyle.current
    val graphBg = if (themeStyle.isDark) Color(0xFF101320).copy(alpha = 0.85f) else Color(0xFF0F172A).copy(alpha = 0.88f)
    val graphBorder = if (themeStyle.isGlass) themeStyle.glassBorderTopColor.copy(alpha = 0.35f) else Color(0xFF28283A)

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(graphBg)
            .border(1.dp, graphBorder, RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 10.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val width = size.width
            val height = size.height
            val dbRange = 18f
            val minLogFreq = ln(20.0)
            val maxLogFreq = ln(20000.0)

            fun freqToX(freq: Double): Float {
                val norm = ((ln(freq.coerceIn(20.0, 20000.0)) - minLogFreq) / (maxLogFreq - minLogFreq)).toFloat()
                return norm * width
            }

            fun dbToY(db: Float): Float {
                val clamped = db.coerceIn(-dbRange, dbRange)
                return height * (0.5f - clamped / (2f * dbRange))
            }

            // Horizontal dB grid lines (-12, -6, 0, +6, +12)
            listOf(-12f, -6f, 0f, 6f, 12f).forEach { db ->
                val y = dbToY(db)
                drawLine(
                    color = if (db == 0f) Color(0x44FFFFFF) else Color(0x18FFFFFF),
                    start = Offset(0f, y),
                    end = Offset(width, y),
                    strokeWidth = if (db == 0f) 1.5f else 1f
                )
            }

            // Vertical log frequency grid lines
            listOf(50.0, 100.0, 200.0, 500.0, 1000.0, 2000.0, 5000.0, 10000.0).forEach { freq ->
                val x = freqToX(freq)
                drawLine(
                    color = Color(0x16FFFFFF),
                    start = Offset(x, 0f),
                    end = Offset(x, height),
                    strokeWidth = 1f
                )
            }

            // Pre-Amp reference line
            if (config.preAmpDb != 0f) {
                val preY = dbToY(config.preAmpDb)
                drawLine(
                    color = secondaryColor.copy(alpha = 0.55f),
                    start = Offset(0f, preY),
                    end = Offset(width, preY),
                    strokeWidth = 1.5f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                )
            }

            // Selected band individual curve
            config.bands.getOrNull(selectedBandIndex)?.let { activeBand ->
                if (activeBand.enabled && activeBand.gainDb != 0f) {
                    val bandColor = BAND_COLORS[selectedBandIndex % BAND_COLORS.size]
                    val bandPath = Path()
                    val steps = 72
                    for (i in 0..steps) {
                        val t = i / steps.toFloat()
                        val freq = 20.0 * 1000.0.pow(t.toDouble())
                        val db = ParametricEqAudioProcessor.computeBandResponseDb(activeBand, freq).toFloat()
                        val x = t * width
                        val y = dbToY(db)
                        if (i == 0) bandPath.moveTo(x, y) else bandPath.lineTo(x, y)
                    }
                    drawPath(
                        path = bandPath,
                        color = bandColor.copy(alpha = 0.45f),
                        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
            }

            // Combined EQ + Pre-Amp curve
            val curvePath = Path()
            val fillPath = Path()
            val steps = 96
            val zeroY = dbToY(0f)

            for (i in 0..steps) {
                val t = i / steps.toFloat()
                val freq = 20.0 * 1000.0.pow(t.toDouble())
                val db = ParametricEqAudioProcessor.computeCombinedResponseDb(config, freq).toFloat()
                val x = t * width
                val y = dbToY(db)
                if (i == 0) {
                    curvePath.moveTo(x, y)
                    fillPath.moveTo(x, zeroY)
                    fillPath.lineTo(x, y)
                } else {
                    curvePath.lineTo(x, y)
                    fillPath.lineTo(x, y)
                }
            }
            fillPath.lineTo(width, zeroY)
            fillPath.close()

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(primaryColor.copy(alpha = 0.25f), Color.Transparent)
                )
            )
            drawPath(
                path = curvePath,
                color = primaryColor,
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )

            // Draw Band Nodes
            config.bands.forEachIndexed { idx, band ->
                val bx = freqToX(band.frequencyHz.toDouble())
                val by = dbToY(if (band.enabled) band.gainDb else 0f)
                val nodeColor = BAND_COLORS[idx % BAND_COLORS.size]
                val isSelected = idx == selectedBandIndex

                if (isSelected) {
                    drawCircle(
                        color = nodeColor.copy(alpha = 0.25f),
                        radius = 10.dp.toPx(),
                        center = Offset(bx, by)
                    )
                }
                drawCircle(
                    color = if (band.enabled) nodeColor else Color.Gray,
                    radius = if (isSelected) 5.5.dp.toPx() else 4.dp.toPx(),
                    center = Offset(bx, by)
                )
            }
        }

        // Frequency scale labels at bottom
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            listOf("20Hz", "100Hz", "1kHz", "10kHz", "20kHz").forEach { label ->
                Text(
                    text = label,
                    color = Color(0x88FFFFFF),
                    fontSize = 9.sp
                )
            }
        }
    }
}

@Composable
private fun PreAmpSection(
    preAmpDb: Float,
    bands: List<ParametricEqBand>,
    onPreAmpChange: (Float) -> Unit,
    onAutoPreAmp: () -> Unit
) {
    val maxBandGain = bands.filter { it.enabled }.maxOfOrNull { it.gainDb } ?: 0f
    val clippingRisk = maxBandGain + preAmpDb > 0.5f

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Pre-Amp (Vorverstärker)",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (clippingRisk) {
                        "Tipp: Auto-Headroom verhindert Übersteuerung bei Boost"
                    } else {
                        "Regelt die Eingangsverstärkung vor den 5 EQ-Bändern"
                    },
                    fontSize = 11.sp,
                    color = if (clippingRisk) Color(0xFFD97706) else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                FilledTonalButton(
                    onClick = onAutoPreAmp,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(30.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = SynapseSurface,
                        contentColor = SynapsePrimary
                    )
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoFixHigh,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Auto", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }

                Spacer(modifier = Modifier.width(8.dp))

                Text(
                    text = String.format(Locale.US, "%+.1f dB", preAmpDb),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (preAmpDb != 0f) SynapsePrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(64.dp)
                )
            }
        }

        Slider(
            value = preAmpDb,
            onValueChange = { onPreAmpChange((it * 2f).toInt() / 2f) },
            valueRange = ParametricEqDefaults.MIN_GAIN_DB..ParametricEqDefaults.MAX_GAIN_DB,
            colors = SliderDefaults.colors(
                thumbColor = SynapseSecondary,
                activeTrackColor = SynapseSecondary,
                inactiveTrackColor = MaterialTheme.colorScheme.outlineVariant
            ),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun BandSelectorChip(
    band: ParametricEqBand,
    accentColor: Color,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (isSelected) accentColor.copy(alpha = 0.22f) else SynapseSurface,
        border = androidx.compose.foundation.BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) accentColor else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(if (band.enabled) accentColor else MaterialTheme.colorScheme.onSurfaceVariant)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "B${band.index + 1}",
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = ParametricEqDefaults.formatFrequency(band.frequencyHz),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 10.sp,
                maxLines = 1
            )
            Text(
                text = if (!band.enabled) "Aus" else String.format(Locale.US, "%+.1f", band.gainDb),
                color = if (!band.enabled) MaterialTheme.colorScheme.onSurfaceVariant else if (band.gainDb != 0f) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun BandEditorSection(
    band: ParametricEqBand,
    accentColor: Color,
    onBandUpdate: (ParametricEqBand) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = SynapseSurface,
        border = synapseGlassBorder(),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            // Band Title + On/Off Switch
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(accentColor)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Band ${band.index + 1} (${band.filterType.label})",
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Switch(
                    checked = band.enabled,
                    onCheckedChange = { enabled ->
                        onBandUpdate(band.copy(enabled = enabled))
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = accentColor,
                        checkedTrackColor = accentColor.copy(alpha = 0.45f)
                    )
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Filter Type Selector
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EqFilterType.entries.forEach { type ->
                    val selected = band.filterType == type
                    FilterChip(
                        selected = selected,
                        onClick = { onBandUpdate(band.copy(filterType = type)) },
                        label = {
                            Text(
                                text = type.label,
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accentColor,
                            selectedLabelColor = Color.Black,
                            containerColor = SynapseSurfaceVariant,
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = MaterialTheme.colorScheme.outlineVariant,
                            selectedBorderColor = accentColor
                        ),
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Frequency Slider (Logarithmic 20 Hz .. 20 kHz)
            val freqNorm = freqToNormalized(band.frequencyHz)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Frequenz", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                Text(
                    text = ParametricEqDefaults.formatFrequency(band.frequencyHz),
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Slider(
                value = freqNorm,
                onValueChange = { norm ->
                    val newFreq = normalizedToFreq(norm)
                    onBandUpdate(band.copy(frequencyHz = newFreq))
                },
                enabled = band.enabled,
                valueRange = 0f..1f,
                colors = SliderDefaults.colors(
                    thumbColor = accentColor,
                    activeTrackColor = accentColor,
                    inactiveTrackColor = MaterialTheme.colorScheme.outlineVariant
                )
            )

            // Gain Slider (-15 .. +15 dB)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Gain (Pegel)", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                Text(
                    text = String.format(Locale.US, "%+.1f dB", band.gainDb),
                    color = if (band.gainDb != 0f) accentColor else MaterialTheme.colorScheme.onSurface,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Slider(
                value = band.gainDb,
                onValueChange = { gain ->
                    val snapped = (gain * 2f).toInt() / 2f
                    onBandUpdate(band.copy(gainDb = snapped))
                },
                enabled = band.enabled,
                valueRange = ParametricEqDefaults.MIN_GAIN_DB..ParametricEqDefaults.MAX_GAIN_DB,
                colors = SliderDefaults.colors(
                    thumbColor = accentColor,
                    activeTrackColor = accentColor,
                    inactiveTrackColor = MaterialTheme.colorScheme.outlineVariant
                )
            )

            // Q-Factor Slider (0.3 .. 10.0)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Q-Faktor (Bandbreite)", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                Text(
                    text = String.format(Locale.US, "Q %.2f", band.qFactor),
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Slider(
                value = qToNormalized(band.qFactor),
                onValueChange = { norm ->
                    val newQ = normalizedToQ(norm)
                    onBandUpdate(band.copy(qFactor = newQ))
                },
                enabled = band.enabled,
                valueRange = 0f..1f,
                colors = SliderDefaults.colors(
                    thumbColor = accentColor,
                    activeTrackColor = accentColor,
                    inactiveTrackColor = MaterialTheme.colorScheme.outlineVariant
                )
            )
        }
    }
}

private fun freqToNormalized(freqHz: Float): Float {
    val minLog = ln(ParametricEqDefaults.MIN_FREQ_HZ.toDouble())
    val maxLog = ln(ParametricEqDefaults.MAX_FREQ_HZ.toDouble())
    return ((ln(freqHz.toDouble().coerceIn(20.0, 20000.0)) - minLog) / (maxLog - minLog)).toFloat()
}

private fun normalizedToFreq(norm: Float): Float {
    val freq = ParametricEqDefaults.MIN_FREQ_HZ * 1000.0.pow(norm.toDouble().coerceIn(0.0, 1.0))
    return freq.toFloat().coerceIn(ParametricEqDefaults.MIN_FREQ_HZ, ParametricEqDefaults.MAX_FREQ_HZ)
}

private fun qToNormalized(q: Float): Float {
    val minLog = ln(ParametricEqDefaults.MIN_Q.toDouble())
    val maxLog = ln(ParametricEqDefaults.MAX_Q.toDouble())
    return ((ln(q.toDouble().coerceIn(0.3, 10.0)) - minLog) / (maxLog - minLog)).toFloat()
}

private fun normalizedToQ(norm: Float): Float {
    val ratio = ParametricEqDefaults.MAX_Q / ParametricEqDefaults.MIN_Q
    val q = ParametricEqDefaults.MIN_Q * ratio.toDouble().pow(norm.toDouble().coerceIn(0.0, 1.0))
    return ((q * 20.0).toInt() / 20.0).toFloat().coerceIn(ParametricEqDefaults.MIN_Q, ParametricEqDefaults.MAX_Q)
}
