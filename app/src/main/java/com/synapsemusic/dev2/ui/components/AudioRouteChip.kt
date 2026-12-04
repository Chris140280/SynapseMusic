package com.synapsemusic.dev2.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Speaker
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.synapsemusic.dev2.model.AudioRoute
import com.synapsemusic.dev2.model.AudioRouteType

@Composable
fun AudioRouteChip(
    route: AudioRoute,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val icon = when (route.type) {
        AudioRouteType.WIRED_HEADPHONES -> Icons.Default.Headphones
        AudioRouteType.USB_DAC -> Icons.Default.Usb
        AudioRouteType.BLUETOOTH -> Icons.Default.Bluetooth
        AudioRouteType.SPEAKER -> Icons.Default.Speaker
        AudioRouteType.OTHER -> Icons.Default.Headphones
    }

    val chipColor = when (route.type) {
        AudioRouteType.USB_DAC -> Color(0xFF2E7D32)
        AudioRouteType.WIRED_HEADPHONES -> Color(0xFF1565C0)
        AudioRouteType.BLUETOOTH -> Color(0xFF00838F)
        else -> MaterialTheme.colorScheme.surfaceVariant
    }

    Row(
        modifier = modifier
            .background(chipColor.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = route.displayLabel,
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
        )
    }
}
