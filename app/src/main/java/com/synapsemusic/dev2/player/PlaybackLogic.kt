package com.synapsemusic.dev2.player

import androidx.media3.common.Player

/**
 * Reine, framework-unabhängige Wiedergabelogik (Unit-testbar).
 * Wird vom PlaybackService und von der UI verwendet.
 */
object PlaybackLogic {

    /** Repeat-Modus zyklisch weiterschalten: AUS -> ALLE -> EINER -> AUS. */
    fun nextRepeatMode(current: Int): Int = when (current) {
        Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
        Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
        else -> Player.REPEAT_MODE_OFF
    }

    data class QueueSnapshot(
        val mediaIds: List<String>,
        val currentIndex: Int,
        val positionMs: Long,
        val shuffleEnabled: Boolean,
        val repeatMode: Int
    )

    /**
     * Erfasst den aktuellen Queue-Zustand zum Persistieren.
     * Liefert null, wenn die Queue leer oder nur aus leeren IDs besteht.
     */
    fun captureQueueSnapshot(
        allMediaIds: List<String>,
        currentIndex: Int,
        positionMs: Long,
        shuffleEnabled: Boolean,
        repeatMode: Int
    ): QueueSnapshot? {
        val ids = allMediaIds.filter { it.isNotBlank() }
        if (ids.isEmpty()) return null
        return QueueSnapshot(
            mediaIds = ids,
            currentIndex = currentIndex.coerceIn(0, ids.lastIndex),
            positionMs = positionMs.coerceAtLeast(0L),
            shuffleEnabled = shuffleEnabled,
            repeatMode = repeatMode
        )
    }

    /**
     * Lineare Lautstärke-Rampe für Fade-In beim automatischen Titelwechsel.
     * fraction 0f -> 0.0 (stumm), 1f -> 1.0 (volle Lautstärke).
     */
    fun fadeInVolume(fraction: Float): Float = fraction.coerceIn(0f, 1f)

    /** Verbleibende Sleep-Timer-Zeit in ms (nie negativ). */
    fun sleepTimerRemainingMs(totalMs: Long, elapsedMs: Long): Long =
        (totalMs - elapsedMs).coerceAtLeast(0L)

    /** Dauer eines Fade-In in ms. */
    const val FADE_IN_DURATION_MS = 400L

    /** Anzahl der Volume-Schritte des Fade-In. */
    const val FADE_IN_STEPS = 10
}
