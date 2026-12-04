package com.synapsemusic.dev2.model

enum class QualityTier {
    STANDARD,      // MP3, AAC lossy (<= 320 kbps)
    CD_LOSSLESS,   // 16-bit / 44.1 kHz FLAC, ALAC, WAV
    HI_RES,        // 24-bit / >= 48 kHz up to 192 kHz FLAC/ALAC/WAV
    HI_RES_DSD     // DSD64 / DSD128 / DSD256 (DSF, DFF)
}

data class AudioQuality(
    val format: String,             // FLAC, ALAC, WAV, DSD, MP3, OPUS
    val sampleRate: Int,            // in Hz (e.g. 44100, 96000, 192000)
    val bitDepth: Int,              // 16, 24, 32 bit
    val bitrateKbps: Int,           // in kbps
    val isLossless: Boolean
) {
    val tier: QualityTier
        get() = when {
            format.equals("DSD", ignoreCase = true) -> QualityTier.HI_RES_DSD
            isLossless && (sampleRate >= 48000 || bitDepth >= 24) -> QualityTier.HI_RES
            isLossless -> QualityTier.CD_LOSSLESS
            else -> QualityTier.STANDARD
        }

    val displayString: String
        get() {
            val khz = sampleRate / 1000.0
            val khzStr = if (khz % 1.0 == 0.0) "${khz.toInt()}" else "%.1f".format(khz)
            return when (tier) {
                QualityTier.HI_RES_DSD -> "DSD • ${khzStr} kHz"
                QualityTier.HI_RES -> "$format • ${bitDepth}-bit / ${khzStr} kHz"
                QualityTier.CD_LOSSLESS -> "$format • ${bitDepth}-bit / ${khzStr} kHz (CD Quality)"
                QualityTier.STANDARD -> "$format • $bitrateKbps kbps"
            }
        }
}
