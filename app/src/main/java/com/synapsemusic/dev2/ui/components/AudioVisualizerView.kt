package com.synapsemusic.dev2.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.synapsemusic.dev2.ui.theme.SynapsePrimary
import kotlin.math.cos
import kotlin.math.sin

enum class VisualizerMode(val title: String, val icon: ImageVector) {
    PEPPY_METER("Peppy VU", Icons.Default.Speed),
    SPECTRUM_ANALYZER("Spektrum", Icons.Default.BarChart),
    WAVEFORM_SCOPE("Oszilloskop", Icons.AutoMirrored.Filled.ShowChart),
    CIRCULAR_PULSE("Vinyl Pulsar", Icons.Default.Album)
}

@Composable
fun AudioVisualizerView(
    mode: VisualizerMode,
    isPlaying: Boolean,
    currentPositionMs: Long,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(130.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF0C0C12))
    ) {
        when (mode) {
            VisualizerMode.PEPPY_METER -> PeppyMeterView(isPlaying = isPlaying, currentPositionMs = currentPositionMs, modifier = Modifier.fillMaxSize())
            VisualizerMode.SPECTRUM_ANALYZER -> SpectrumAnalyzerView(isPlaying = isPlaying, currentPositionMs = currentPositionMs, modifier = Modifier.fillMaxSize())
            VisualizerMode.WAVEFORM_SCOPE -> WaveformScopeView(isPlaying = isPlaying, currentPositionMs = currentPositionMs, modifier = Modifier.fillMaxSize())
            VisualizerMode.CIRCULAR_PULSE -> CircularPulseView(isPlaying = isPlaying, currentPositionMs = currentPositionMs, modifier = Modifier.fillMaxSize())
        }
    }
}

// ==========================================
// 1. Spectrum Analyzer Mode (16-band graphic bars)
// ==========================================
@Composable
fun SpectrumAnalyzerView(
    isPlaying: Boolean,
    currentPositionMs: Long,
    modifier: Modifier = Modifier
) {
    val timeFactor = if (isPlaying) currentPositionMs.toDouble() else 0.0

    Canvas(modifier = modifier.fillMaxSize().padding(12.dp)) {
        val width = size.width
        val height = size.height
        val numBars = 16
        val barGap = 6.dp.toPx()
        val barWidth = ((width - (numBars - 1) * barGap) / numBars)

        for (i in 0 until numBars) {
            val wave = (sin(timeFactor / 120.0 + i * 0.45) + 1.0) / 2.0
            val secondaryWave = (cos(timeFactor / 80.0 - i * 0.3) + 1.0) / 2.0
            val intensity = if (isPlaying) ((wave * 0.7 + secondaryWave * 0.3) * 0.85 + 0.15).toFloat() else 0.08f
            val barHeight = intensity * height
            val left = i * (barWidth + barGap)
            val top = height - barHeight

            val barBrush = Brush.verticalGradient(
                colors = listOf(
                    Color(0xFFEF4444),
                    Color(0xFFFFD700),
                    Color(0xFF60D5FA),
                    Color(0xFF9D85FF)
                ),
                startY = top,
                endY = height
            )

            drawRoundRect(
                brush = barBrush,
                topLeft = Offset(left, top),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
            )

            val peakTop = (top - 6.dp.toPx()).coerceAtLeast(0f)
            drawRoundRect(
                color = Color.White,
                topLeft = Offset(left, peakTop),
                size = Size(barWidth, 3.dp.toPx()),
                cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
            )
        }
    }
}

// ==========================================
// 2. Oscilloscope Waveform Scope Mode
// ==========================================
@Composable
fun WaveformScopeView(
    isPlaying: Boolean,
    currentPositionMs: Long,
    modifier: Modifier = Modifier
) {
    val timeFactor = if (isPlaying) currentPositionMs.toDouble() else 0.0

    Canvas(modifier = modifier.fillMaxSize()) {
        val width = size.width
        val height = size.height
        val centerY = height / 2f

        val path = Path()
        val numPoints = 120

        for (i in 0..numPoints) {
            val x = (i.toFloat() / numPoints) * width
            val normX = (i.toFloat() / numPoints) * 4f * Math.PI.toFloat()
            val mult = if (isPlaying) 1f else 0.2f
            val amp = (height * 0.35f * sin(normX * 1.5f + timeFactor / 150.0) * cos(normX * 0.5f - timeFactor / 200.0)).toFloat() * mult
            val y = centerY + amp

            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }

        drawPath(
            path = path,
            color = Color(0xFF60D5FA).copy(alpha = 0.3f),
            style = Stroke(width = 8.dp.toPx())
        )
        drawPath(
            path = path,
            brush = Brush.horizontalGradient(
                listOf(Color(0xFF9D85FF), Color(0xFF60D5FA), Color(0xFFFFD700), Color(0xFFF43F5E))
            ),
            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
        )

        drawLine(
            color = Color(0xFF222230),
            start = Offset(0f, centerY),
            end = Offset(width, centerY),
            strokeWidth = 1.dp.toPx()
        )
    }
}

// ==========================================
// 3. Circular Vinyl Pulsar Mode
// ==========================================
@Composable
fun CircularPulseView(
    isPlaying: Boolean,
    currentPositionMs: Long,
    modifier: Modifier = Modifier
) {
    val timeFactor = if (isPlaying) currentPositionMs.toDouble() else 0.0
    val rotation = (timeFactor / 25.0).toFloat() % 360f
    val pulseScale = if (isPlaying) (1.0 + sin(timeFactor / 150.0) * 0.08).toFloat() else 1.0f

    Canvas(modifier = modifier.fillMaxSize()) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val maxRadius = (size.height / 2f) * 0.85f * pulseScale

        if (isPlaying) {
            val numRays = 32
            for (i in 0 until numRays) {
                val angleRad = Math.toRadians((i * (360f / numRays) + rotation).toDouble())
                val rayVariation = (sin(timeFactor / 80.0 + i) + 1.0) / 2.0
                val rayLen = maxRadius + (rayVariation * 25.dp.toPx()).toFloat()
                val endX = center.x + (rayLen * cos(angleRad)).toFloat()
                val endY = center.y + (rayLen * sin(angleRad)).toFloat()

                drawLine(
                    color = Color(0xFF9D85FF).copy(alpha = 0.6f),
                    start = center,
                    end = Offset(endX, endY),
                    strokeWidth = 2.dp.toPx()
                )
            }
        }

        drawCircle(color = Color(0xFF111118), radius = maxRadius, center = center)
        drawCircle(color = Color(0xFF222230), radius = maxRadius * 0.8f, center = center, style = Stroke(width = 1.5.dp.toPx()))
        drawCircle(color = Color(0xFF222230), radius = maxRadius * 0.6f, center = center, style = Stroke(width = 1.5.dp.toPx()))

        drawCircle(
            brush = Brush.radialGradient(listOf(Color(0xFFFFD700), Color(0xFF9D85FF)), center = center, radius = maxRadius * 0.35f),
            radius = maxRadius * 0.35f,
            center = center
        )

        drawCircle(color = Color(0xFF0C0C12), radius = 6.dp.toPx(), center = center)
    }
}
