package com.synapsemusic.dev2.ui.components

import android.net.Uri
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.synapsemusic.dev2.ui.theme.SynapseMusicTheme
import com.synapsemusic.dev2.ui.theme.SynapsePrimary
import kotlinx.coroutines.isActive
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun VinylTurntableView(
    albumArtUri: Uri?,
    isPlaying: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isRadio: Boolean = false,
) {
    val primaryColor = SynapsePrimary
    var rotationAngle by remember { mutableFloatStateOf(0f) }
    var imageFailed by remember(albumArtUri) { mutableStateOf(false) }
    var boxSize by remember { mutableStateOf(IntSize.Zero) }

    LaunchedEffect(isPlaying) {
        if (isPlaying) {
            var lastFrameTimeNanos = withFrameNanos { it }
            while (isActive) {
                val frameTimeNanos = withFrameNanos { it }
                val deltaSec = ((frameTimeNanos - lastFrameTimeNanos) / 1_000_000_000f)
                    .coerceIn(0f, 0.1f)
                lastFrameTimeNanos = frameTimeNanos
                rotationAngle = (rotationAngle + (deltaSec * 55f)) % 360f
            }
        }
    }

    val tonearmAngle by animateFloatAsState(
        targetValue = if (isPlaying) 23f else 0f,
        animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing),
        label = "tonearm_angle"
    )

    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .onSizeChanged { boxSize = it }
            .shadow(16.dp, RoundedCornerShape(24.dp))
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF23232E),
                        Color(0xFF171720),
                        Color(0xFF121218)
                    )
                )
            )
            .border(
                width = 1.dp,
                color = Color.White.copy(alpha = 0.08f),
                shape = RoundedCornerShape(24.dp)
            )
            .semantics {
                contentDescription = "Plattenspieler, tippen um zum Albumcover zurückzukehren"
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
    ) {
        val density = LocalDensity.current
        val boxWidthPx = boxSize.width.toFloat()
        val boxHeightPx = boxSize.height.toFloat()
        val minDimPx = minOf(boxWidthPx, boxHeightPx)

        val platterCenter = Offset(boxWidthPx * 0.44f, boxHeightPx * 0.52f)
        val platterRadiusPx = minDimPx * 0.425f
        val vinylRadiusPx = minDimPx * 0.40f
        val labelRadiusPx = minDimPx * 0.195f
        val labelDiameterDp = with(density) { (labelRadiusPx * 2f).toDp() }

        // Background platter, recessed well, strobe ring & power LED
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (minDimPx <= 0f) return@Canvas

            // Subtle recessed platter shadow
            drawCircle(
                color = Color(0xFF0A0A0E),
                radius = platterRadiusPx + 4.dp.toPx(),
                center = platterCenter
            )

            // Brushed metal platter rim
            drawCircle(
                brush = Brush.sweepGradient(
                    colors = listOf(
                        Color(0xFF4B4B5C),
                        Color(0xFF8B8B9E),
                        Color(0xFF3A3A47),
                        Color(0xFF757587),
                        Color(0xFF4B4B5C)
                    ),
                    center = platterCenter
                ),
                radius = platterRadiusPx,
                center = platterCenter
            )

            // Strobe dots around platter rim
            val strobeDotCount = 48
            val strobeRadius = platterRadiusPx - 3.dp.toPx()
            for (i in 0 until strobeDotCount) {
                val angleRad = Math.toRadians((i * (360.0 / strobeDotCount)) + if (isPlaying) rotationAngle * 0.5 else 0.0)
                val dotCenter = Offset(
                    platterCenter.x + (strobeRadius * cos(angleRad)).toFloat(),
                    platterCenter.y + (strobeRadius * sin(angleRad)).toFloat()
                )
                drawCircle(
                    color = Color(0xFF1A1A22),
                    radius = 1.2.dp.toPx(),
                    center = dotCenter
                )
            }

            // Tonearm rest post (resting spot when paused)
            val restPos = Offset(boxWidthPx * 0.855f, boxHeightPx * 0.62f)
            drawRoundRect(
                color = Color(0xFF333342),
                topLeft = Offset(restPos.x - 5.dp.toPx(), restPos.y - 3.dp.toPx()),
                size = Size(10.dp.toPx(), 6.dp.toPx()),
                cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
            )

            // Power / Pitch LED indicator in bottom-left corner
            val ledCenter = Offset(22.dp.toPx(), boxHeightPx - 22.dp.toPx())
            if (isPlaying) {
                drawCircle(
                    color = primaryColor.copy(alpha = 0.35f),
                    radius = 8.dp.toPx(),
                    center = ledCenter
                )
            }
            drawCircle(
                color = if (isPlaying) primaryColor else Color(0xFF444452),
                radius = 3.5.dp.toPx(),
                center = ledCenter
            )

            // Start/Stop button accent in bottom-left next to LED
            drawRoundRect(
                color = Color(0xFF2D2D3A),
                topLeft = Offset(38.dp.toPx(), boxHeightPx - 28.dp.toPx()),
                size = Size(18.dp.toPx(), 12.dp.toPx()),
                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
            )
        }

        // Rotating Vinyl Disc + Center Album Art Label
        if (minDimPx > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        rotationZ = rotationAngle
                        transformOrigin = TransformOrigin(
                            pivotFractionX = platterCenter.x / boxWidthPx.coerceAtLeast(1f),
                            pivotFractionY = platterCenter.y / boxHeightPx.coerceAtLeast(1f)
                        )
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    // Vinyl outer edge & body
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFF191920),
                                Color(0xFF0C0C10),
                                Color(0xFF16161D),
                                Color(0xFF08080B)
                            ),
                            center = platterCenter,
                            radius = vinylRadiusPx
                        ),
                        radius = vinylRadiusPx,
                        center = platterCenter
                    )

                    // Outer edge rim highlight
                    drawCircle(
                        color = Color.White.copy(alpha = 0.10f),
                        radius = vinylRadiusPx,
                        center = platterCenter,
                        style = Stroke(width = 1.dp.toPx())
                    )

                    // Concentric vinyl grooves
                    val grooveStart = labelRadiusPx + 6.dp.toPx()
                    val grooveEnd = vinylRadiusPx - 5.dp.toPx()
                    val grooveCount = 14
                    for (i in 0..grooveCount) {
                        val fraction = i / grooveCount.toFloat()
                        val r = grooveStart + (grooveEnd - grooveStart) * fraction
                        val alpha = if (i % 3 == 0) 0.14f else 0.06f
                        drawCircle(
                            color = Color(0xFF8888A0).copy(alpha = alpha),
                            radius = r,
                            center = platterCenter,
                            style = Stroke(width = 0.8.dp.toPx())
                        )
                    }

                    // Subtle rotating groove marker so movement is unmistakable even on dark covers
                    val markerAngle = Math.toRadians(35.0)
                    val markerRadius = grooveStart + (grooveEnd - grooveStart) * 0.55f
                    drawArc(
                        color = Color.White.copy(alpha = 0.09f),
                        startAngle = 20f,
                        sweepAngle = 42f,
                        useCenter = false,
                        topLeft = Offset(
                            platterCenter.x - markerRadius,
                            platterCenter.y - markerRadius
                        ),
                        size = Size(markerRadius * 2f, markerRadius * 2f),
                        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                    )
                    drawCircle(
                        color = primaryColor.copy(alpha = 0.25f),
                        radius = 1.5.dp.toPx(),
                        center = Offset(
                            platterCenter.x + ((labelRadiusPx + 3.dp.toPx()) * cos(markerAngle)).toFloat(),
                            platterCenter.y + ((labelRadiusPx + 3.dp.toPx()) * sin(markerAngle)).toFloat()
                        )
                    )
                }

                // Center Label with currently playing Album Cover
                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                x = (platterCenter.x - labelRadiusPx).roundToInt(),
                                y = (platterCenter.y - labelRadiusPx).roundToInt()
                            )
                        }
                        .size(labelDiameterDp)
                        .clip(CircleShape)
                        .background(Color(0xFF22222E))
                        .border(2.dp, Color(0xFF343444), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (albumArtUri != null && !imageFailed) {
                        AsyncImage(
                            model = albumArtUri,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            onError = { imageFailed = true },
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = if (isRadio) Icons.Default.Radio else Icons.Default.MusicNote,
                            contentDescription = null,
                            tint = primaryColor,
                            modifier = Modifier.size(labelDiameterDp * 0.45f)
                        )
                    }

                    // Subtle center label rim & spindle hole
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF14141B).copy(alpha = 0.85f))
                            .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFD0D4DC))
                        )
                    }
                }
            }
        }

        // Fixed specular light sheen across the spinning vinyl + Tonearm assembly on top
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (minDimPx <= 0f) return@Canvas

            // Static light reflection across vinyl surface
            drawArc(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.0f),
                        Color.White.copy(alpha = 0.11f),
                        Color.White.copy(alpha = 0.0f)
                    )
                ),
                startAngle = -55f,
                sweepAngle = 38f,
                useCenter = true,
                topLeft = Offset(platterCenter.x - vinylRadiusPx, platterCenter.y - vinylRadiusPx),
                size = Size(vinylRadiusPx * 2f, vinylRadiusPx * 2f)
            )
            drawArc(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.0f),
                        Color.White.copy(alpha = 0.08f),
                        Color.White.copy(alpha = 0.0f)
                    )
                ),
                startAngle = 125f,
                sweepAngle = 38f,
                useCenter = true,
                topLeft = Offset(platterCenter.x - vinylRadiusPx, platterCenter.y - vinylRadiusPx),
                size = Size(vinylRadiusPx * 2f, vinylRadiusPx * 2f)
            )

            // Tonearm pivot & animated arm
            val pivot = Offset(boxWidthPx * 0.855f, boxHeightPx * 0.165f)
            val armLength = minDimPx * 0.53f
            val counterweightLength = minDimPx * 0.095f

            // Gimbal base ring
            drawCircle(
                color = Color(0xFF0E0E14),
                radius = 19.dp.toPx(),
                center = pivot
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF6B6B7E), Color(0xFF2B2B38)),
                    center = pivot,
                    radius = 16.dp.toPx()
                ),
                radius = 16.dp.toPx(),
                center = pivot
            )

            rotate(degrees = tonearmAngle, pivot = pivot) {
                val armEnd = Offset(pivot.x, pivot.y + armLength)
                val headAngleOffset = Offset(armEnd.x - 10.dp.toPx(), armEnd.y + 18.dp.toPx())

                // Drop shadow
                drawLine(
                    color = Color.Black.copy(alpha = 0.45f),
                    start = Offset(pivot.x + 2.dp.toPx(), pivot.y - counterweightLength + 3.dp.toPx()),
                    end = Offset(armEnd.x + 2.dp.toPx(), armEnd.y + 3.dp.toPx()),
                    strokeWidth = 5.dp.toPx(),
                    cap = StrokeCap.Round
                )

                // Counterweight at rear
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(Color(0xFF5A5A6A), Color(0xFF9E9EB0), Color(0xFF424250)),
                        startX = pivot.x - 7.dp.toPx(),
                        endX = pivot.x + 7.dp.toPx()
                    ),
                    topLeft = Offset(pivot.x - 7.dp.toPx(), pivot.y - counterweightLength - 4.dp.toPx()),
                    size = Size(14.dp.toPx(), 16.dp.toPx()),
                    cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                )

                // Tonearm metallic tube
                drawLine(
                    brush = Brush.horizontalGradient(
                        colors = listOf(Color(0xFF9094A4), Color(0xFFE4E7F0), Color(0xFF6A6E7D)),
                        startX = pivot.x - 2.5.dp.toPx(),
                        endX = pivot.x + 2.5.dp.toPx()
                    ),
                    start = Offset(pivot.x, pivot.y - counterweightLength + 10.dp.toPx()),
                    end = armEnd,
                    strokeWidth = 4.5.dp.toPx(),
                    cap = StrokeCap.Round
                )

                // Angled headshell & cartridge
                drawLine(
                    color = Color(0xFF282834),
                    start = armEnd,
                    end = headAngleOffset,
                    strokeWidth = 7.dp.toPx(),
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = Color(0xFFD0D4E0),
                    start = armEnd,
                    end = headAngleOffset,
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round
                )

                // Stylus needle tip accent
                drawCircle(
                    color = primaryColor,
                    radius = 2.2.dp.toPx(),
                    center = headAngleOffset
                )
            }

            // Top pivot cap
            drawCircle(
                color = Color(0xFFD0D4E0),
                radius = 5.dp.toPx(),
                center = pivot
            )
            drawCircle(
                color = Color(0xFF3A3A48),
                radius = 2.dp.toPx(),
                center = pivot
            )
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0A0A0F)
@Composable
private fun VinylTurntableViewPlayingPreview() {
    SynapseMusicTheme {
        Box(modifier = Modifier.padding(16.dp)) {
            VinylTurntableView(
                albumArtUri = null,
                isPlaying = true,
                onClick = {},
                modifier = Modifier.size(280.dp)
            )
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0A0A0F)
@Composable
private fun VinylTurntableViewPausedPreview() {
    SynapseMusicTheme {
        Box(modifier = Modifier.padding(16.dp)) {
            VinylTurntableView(
                albumArtUri = null,
                isPlaying = false,
                onClick = {},
                modifier = Modifier.size(280.dp)
            )
        }
    }
}
