package com.synapsemusic.dev2

import androidx.media3.common.Player
import com.synapsemusic.dev2.player.PlaybackLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4

@RunWith(JUnit4::class)
class PlaybackLogicTest {

    @Test
    fun repeatModeCyclesThroughAllStates() {
        var mode = Player.REPEAT_MODE_OFF
        mode = PlaybackLogic.nextRepeatMode(mode)
        assertEquals(Player.REPEAT_MODE_ALL, mode)
        mode = PlaybackLogic.nextRepeatMode(mode)
        assertEquals(Player.REPEAT_MODE_ONE, mode)
        mode = PlaybackLogic.nextRepeatMode(mode)
        assertEquals(Player.REPEAT_MODE_OFF, mode)
    }

    @Test
    fun repeatModeFromUnknownStateGoesToOff() {
        assertEquals(Player.REPEAT_MODE_OFF, PlaybackLogic.nextRepeatMode(99))
    }

    @Test
    fun queueSnapshotCapturesAndClampsState() {
        val snapshot = PlaybackLogic.captureQueueSnapshot(
            allMediaIds = listOf("1", "", "2", "3"),
            currentIndex = 99,
            positionMs = -50L,
            shuffleEnabled = true,
            repeatMode = Player.REPEAT_MODE_ONE
        )
        assertEquals(listOf("1", "2", "3"), snapshot?.mediaIds)
        assertEquals(2, snapshot?.currentIndex) // geclampt auf letzten gültigen Index
        assertEquals(0L, snapshot?.positionMs)   // nie negativ
        assertEquals(true, snapshot?.shuffleEnabled)
        assertEquals(Player.REPEAT_MODE_ONE, snapshot?.repeatMode)
    }

    @Test
    fun queueSnapshotIsNullForEmptyQueue() {
        assertNull(PlaybackLogic.captureQueueSnapshot(emptyList(), 0, 0L, false, Player.REPEAT_MODE_OFF))
        assertNull(PlaybackLogic.captureQueueSnapshot(listOf("", "  "), 0, 0L, false, Player.REPEAT_MODE_OFF))
    }

    @Test
    fun fadeInVolumeRampsFromZeroToOne() {
        assertEquals(0f, PlaybackLogic.fadeInVolume(0f), 0.0001f)
        assertEquals(0.5f, PlaybackLogic.fadeInVolume(0.5f), 0.0001f)
        assertEquals(1f, PlaybackLogic.fadeInVolume(1f), 0.0001f)
        // clamped
        assertEquals(0f, PlaybackLogic.fadeInVolume(-0.5f), 0.0001f)
        assertEquals(1f, PlaybackLogic.fadeInVolume(1.5f), 0.0001f)
    }

    @Test
    fun sleepTimerRemainingNeverNegative() {
        assertEquals(60_000L, PlaybackLogic.sleepTimerRemainingMs(90_000L, 30_000L))
        assertEquals(0L, PlaybackLogic.sleepTimerRemainingMs(30_000L, 45_000L))
        assertTrue(PlaybackLogic.sleepTimerRemainingMs(1_000L, 0L) > 0L)
    }
}
