package com.synapsemusic.dev2.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.synapsemusic.dev2.model.AudioQuality
import com.synapsemusic.dev2.model.QualityTier
import com.synapsemusic.dev2.ui.theme.SynapseHiResGold
import com.synapsemusic.dev2.ui.theme.SynapseLosslessBlue

@Composable
fun HiResBadge(
    quality: AudioQuality,
    modifier: Modifier = Modifier,
    detailed: Boolean = false
) {
    val (bgColor, textColor, label) = when (quality.tier) {
        QualityTier.HI_RES_DSD -> Triple(
            Color(0x28FFD700),
            SynapseHiResGold,
            if (detailed) "DSD • ${quality.sampleRate / 1000}kHz" else "DSD"
        )
        QualityTier.HI_RES -> Triple(
            Color(0x28FFD700),
            SynapseHiResGold,
            if (detailed) "Hi-Res • ${quality.bitDepth}bit/${quality.sampleRate / 1000}kHz" else "Hi-Res"
        )
        QualityTier.CD_LOSSLESS -> Triple(
            Color(0x2838BDF8),
            SynapseLosslessBlue,
            if (detailed) "Lossless • ${quality.bitDepth}bit/44.1kHz" else "Lossless"
        )
        QualityTier.STANDARD -> Triple(
            Color(0x18FFFFFF),
            Color.LightGray,
            if (detailed) "${quality.format} • ${quality.bitrateKbps}kbps" else quality.format
        )
    }

    Box(
        modifier = modifier
            .background(bgColor, RoundedCornerShape(6.dp))
            .border(1.dp, textColor.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.5.sp
        )
    }
}
