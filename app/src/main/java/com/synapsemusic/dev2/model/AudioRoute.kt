package com.synapsemusic.dev2.model

enum class AudioRouteType {
    WIRED_HEADPHONES,
    USB_DAC,
    BLUETOOTH,
    SPEAKER,
    OTHER
}

data class AudioRoute(
    val type: AudioRouteType,
    val name: String,
    val isHiResCapable: Boolean,
    val codecOrDetails: String? = null
) {
    val displayLabel: String
        get() = when (type) {
            AudioRouteType.WIRED_HEADPHONES -> "🎧 Kabel ($name)"
            AudioRouteType.USB_DAC -> "🔌 USB-DAC ($name - Direct PCM)"
            AudioRouteType.BLUETOOTH -> "📶 Bluetooth ($name${if (codecOrDetails != null) " • $codecOrDetails" else ""})"
            AudioRouteType.SPEAKER -> "📱 Lautsprecher"
            AudioRouteType.OTHER -> name
        }
}
