package com.synapsemusic.dev2.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.synapsemusic.dev2.ui.theme.SynapsePrimary
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun PeppyMeterView(
    isPlaying: Boolean,
    currentPositionMs: Long,
    modifier: Modifier = Modifier
) {
    val timeFactor = if (isPlaying) currentPositionMs.toDouble() else 0.0
    val lVal = (sin(timeFactor / 180.0) * 35.0 + cos(timeFactor / 70.0) * 15.0).toFloat()
    val rVal = (cos(timeFactor / 210.0) * 38.0 + sin(timeFactor / 90.0) * 12.0).toFloat()

    val intensity = if (isPlaying) 1f else 0.25f
    val targetL = (lVal * intensity).coerceIn(-48f, 25f)
    val targetR = (rVal * intensity).coerceIn(-48f, 25f)

    val animatedL by animateFloatAsState(
        targetValue = targetL,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
        label = "smooth_l"
    )
    val animatedR by animateFloatAsState(
        targetValue = targetR,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
        label = "smooth_r"
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .height(280.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xFF14141A))
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("PEPPY METER — ANALOG VU", color = SynapsePrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Text("HI-RES DUAL CHANNEL", color = Color.Gray, fontSize = 10.sp)
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SingleVuMeter(channelLabel = "L", needleAngle = animatedL, modifier = Modifier.weight(1f))
            SingleVuMeter(channelLabel = "R", needleAngle = animatedR, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
fun SingleVuMeter(
    channelLabel: String,
    needleAngle: Float,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF22222D), Color(0xFF1A1A24))
                )
            )
            .padding(8.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val width = size.width
            val height = size.height

            val pivot = Offset(width / 2f, height * 1.1f)
            val radius = height * 0.95f

            drawArc(
                color = Color(0xFF2A2A38),
                startAngle = -130f,
                sweepAngle = 80f,
                useCenter = false,
                topLeft = Offset(pivot.x - radius, pivot.y - radius),
                size = androidx.compose.ui.geometry.Size(radius * 2, radius * 2),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx())
            )

            val ticks = listOf(-50f to "-20", -30f to "-10", -15f to "-5", 0f to "0", 25f to "+3")
            ticks.forEach { (angle, _) ->
                val rad = Math.toRadians((angle - 90).toDouble())
                val startDist = radius - 12.dp.toPx()
                val endDist = radius - 4.dp.toPx()
                val start = Offset(
                    pivot.x + (startDist * cos(rad)).toFloat(),
                    pivot.y + (startDist * sin(rad)).toFloat()
                )
                val end = Offset(
                    pivot.x + (endDist * cos(rad)).toFloat(),
                    pivot.y + (endDist * sin(rad)).toFloat()
                )
                val tickColor = if (angle >= 0f) Color(0xFFEF4444) else Color.LightGray
                drawLine(color = tickColor, start = start, end = end, strokeWidth = 1.5.dp.toPx())
            }

            drawArc(
                color = Color(0xFFEF4444).copy(alpha = 0.4f),
                startAngle = -90f,
                sweepAngle = 40f,
                useCenter = false,
                topLeft = Offset(pivot.x - radius, pivot.y - radius),
                size = androidx.compose.ui.geometry.Size(radius * 2, radius * 2),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 4.dp.toPx())
            )

            rotate(degrees = needleAngle, pivot = pivot) {
                drawLine(
                    color = Color(0xFFF3F4F6),
                    start = pivot,
                    end = Offset(pivot.x, pivot.y - radius + 8.dp.toPx()),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            drawCircle(
                color = Color(0xFFD1D5DB),
                radius = 7.dp.toPx(),
                center = pivot
            )
            drawCircle(
                color = Color(0xFF4B5563),
                radius = 4.dp.toPx(),
                center = pivot
            )
        }

        Text(
            text = channelLabel,
            color = Color.LightGray,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.TopStart).padding(4.dp)
        )
        Text(
            text = "VU",
            color = Color.Gray,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.TopEnd).padding(4.dp)
        )
    }
}
