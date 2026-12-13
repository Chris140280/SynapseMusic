package com.synapsemusic.dev2.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.synapsemusic.dev2.AppConstants
import com.synapsemusic.dev2.data.preferences.MusicFolderPreferences
import com.synapsemusic.dev2.model.ParametricEqConfig
import com.synapsemusic.dev2.model.ToneEqConfig
import com.synapsemusic.dev2.model.Track

@OptIn(UnstableApi::class)
class HiResAudioEngine(context: Context) {

    val player: ExoPlayer
    private val parametricEqProcessor = ParametricEqAudioProcessor()
    private val equalizerManager = EqualizerManager(context)
    private val prefs = MusicFolderPreferences(context)

    init {
        equalizerManager.attachProcessor(parametricEqProcessor)

        // Configure AudioSink for Bit-Perfect / Hi-Res output with 64-bit Parametric EQ DSP
        val audioSink = DefaultAudioSink.Builder(context)
            .setEnableFloatOutput(prefs.bitPerfectEnabled.value) // Enables 24-bit / 32-bit float audio pipeline
            .setEnableAudioTrackPlaybackParams(true)
            .setAudioProcessors(arrayOf(parametricEqProcessor))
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

        val httpDataSourceFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(AppConstants.USER_AGENT)
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(10_000)
            .setReadTimeoutMs(15_000)

        val dataSourceFactory = DefaultDataSource.Factory(context, httpDataSourceFactory)

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .setAllowedCapturePolicy(C.ALLOW_CAPTURE_BY_ALL)
            .build()

        player = ExoPlayer.Builder(context, renderersFactory)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .setAudioAttributes(audioAttributes, true) // Handles audio focus automatically
            .setHandleAudioBecomingNoisy(false) // Managed directly by AudioOutputManager for smooth fade
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()

        setAudioOffloadEnabled(prefs.highResOffload.value)
    }

    fun setAudioOffloadEnabled(enabled: Boolean) {
        // Offload umgeht die DSP-AudioProcessor (EQ/Tone) im AudioSink und
        // deaktiviert gapless-fähige Verarbeitung -> bei aktivem DSP erzwingen wir Offload AUS.
        val effectiveEnabled = enabled && !equalizerManager.hasActiveDsp()
        val offloadPrefs = TrackSelectionParameters.AudioOffloadPreferences.Builder()
            .setAudioOffloadMode(
                if (effectiveEnabled) TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_ENABLED
                else TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_DISABLED
            )
            .build()
        player.trackSelectionParameters = player.trackSelectionParameters
            .buildUpon()
            .setAudioOffloadPreferences(offloadPrefs)
            .build()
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

    fun applyParametricEqConfig(config: ParametricEqConfig) {
        equalizerManager.applyConfigToProcessorOnly(config)
    }

    fun reloadParametricEqFromPrefs() {
        equalizerManager.applyConfigToProcessorOnly(equalizerManager.loadConfig())
        equalizerManager.applyToneConfigToProcessorOnly(equalizerManager.loadToneConfig())
    }

    fun applyToneEqConfig(config: ToneEqConfig) {
        equalizerManager.applyToneConfigToProcessorOnly(config)
    }

    fun reloadToneEqFromPrefs() {
        equalizerManager.applyToneConfigToProcessorOnly(equalizerManager.loadToneConfig())
    }

    fun release() {
        player.release()
        equalizerManager.release()
    }
}
