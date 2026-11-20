package dev.chf.synapsemusic.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import dev.chf.synapsemusic.model.Track

class HiResAudioEngine(private val context: Context) {

    val player: ExoPlayer
    private val equalizerManager = EqualizerManager(context)

    init {
        // Configure AudioSink for Bit-Perfect / Hi-Res output
        val audioSink = DefaultAudioSink.Builder(context)
            .setEnableFloatOutput(true) // Enables 24-bit / 32-bit float audio pipeline
            .setEnableAudioTrackPlaybackParams(true)
            .build()

        val renderersFactory = object : DefaultRenderersFactory(context) {
            @OptIn(UnstableApi::class)
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return audioSink
            }
        }.apply {
            setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER)
        }

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .setAllowedCapturePolicy(C.ALLOW_CAPTURE_BY_ALL)
            .build()

        player = ExoPlayer.Builder(context, renderersFactory)
            .setAudioAttributes(audioAttributes, true) // Handles audio focus automatically
            .setHandleAudioBecomingNoisy(false) // Managed directly by AudioOutputManager for smooth fade
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()

        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    val sessionId = player.audioSessionId
                    if (sessionId != C.AUDIO_SESSION_ID_UNSET && sessionId != -1) {
                        equalizerManager.initialize(sessionId)
                    }
                }
            }
        })
    }

    fun playTrack(track: Track) {
        val mediaItem = MediaItem.Builder()
            .setMediaId(track.id.toString())
            .setUri(track.contentUri)
            .setMediaMetadata(
                androidx.media3.common.MediaMetadata.Builder()
                    .setTitle(track.title)
                    .setArtist(track.artist)
                    .setAlbumTitle(track.album)
                    .setArtworkUri(track.albumArtUri)
                    .build()
            )
            .build()

        player.setMediaItem(mediaItem)
        player.prepare()
        player.play()
    }

    fun playTrackList(tracks: List<Track>, startIndex: Int = 0) {
        val mediaItems = tracks.map { track ->
            MediaItem.Builder()
                .setMediaId(track.id.toString())
                .setUri(track.contentUri)
                .setMediaMetadata(
                    androidx.media3.common.MediaMetadata.Builder()
                        .setTitle(track.title)
                        .setArtist(track.artist)
                        .setAlbumTitle(track.album)
                        .setArtworkUri(track.albumArtUri)
                        .build()
                )
                .build()
        }

        player.setMediaItems(mediaItems, startIndex, 0L)
        player.prepare()
        player.play()
    }

    fun setEqualizerEnabled(enabled: Boolean) {
        equalizerManager.isEnabled = enabled
    }

    fun isEqualizerEnabled(): Boolean = equalizerManager.isEnabled

    fun setEqualizerBand(bandIndex: Int, gainDb: Float) {
        equalizerManager.setBandLevel(bandIndex, gainDb)
    }

    fun getEqualizerBandCount(): Int = equalizerManager.getNumberOfBands()

    fun getEqualizerBandLevel(bandIndex: Int): Float = equalizerManager.getBandLevel(bandIndex)

    fun getEqualizerCenterFreqLabel(bandIndex: Int): String = equalizerManager.getCenterFrequencyLabel(bandIndex)

    fun getEqualizerPresets(): List<String> = equalizerManager.getPresets()

    fun getCurrentEqualizerPreset(): Int = equalizerManager.currentPreset

    fun setEqualizerPreset(presetIndex: Int) {
        equalizerManager.usePreset(presetIndex)
    }

    fun resetEqualizerBands() {
        equalizerManager.resetBands()
    }

    fun release() {
        player.release()
        equalizerManager.release()
    }
}
