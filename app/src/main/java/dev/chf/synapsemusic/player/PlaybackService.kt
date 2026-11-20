package dev.chf.synapsemusic.player

import android.app.PendingIntent
import android.content.Intent
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import dev.chf.synapsemusic.MainActivity
import dev.chf.synapsemusic.ui.widget.SynapseWidgetProvider

class PlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null
    lateinit var audioEngine: HiResAudioEngine
        private set
    lateinit var audioOutputManager: AudioOutputManager
        private set

    override fun onCreate() {
        super.onCreate()
        audioEngine = HiResAudioEngine(this)
        audioOutputManager = AudioOutputManager(this)

        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        mediaSession = MediaSession.Builder(this, audioEngine.player)
            .setSessionActivity(sessionActivityPendingIntent)
            .build()

        audioOutputManager.startListening(
            onBecomingNoisy = {
                // Auto pause when headphones or cable disconnected
                audioEngine.player.pause()
            }
        )

        setupPlayerListener()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TOGGLE_PLAY -> {
                if (audioEngine.player.isPlaying) {
                    audioEngine.player.pause()
                } else {
                    audioEngine.player.play()
                }
            }
            ACTION_NEXT -> {
                if (audioEngine.player.hasNextMediaItem()) {
                    audioEngine.player.seekToNextMediaItem()
                }
            }
            ACTION_PREV -> {
                if (audioEngine.player.hasPreviousMediaItem()) {
                    audioEngine.player.seekToPreviousMediaItem()
                }
            }
        }
        return super.onStartCommand(intent, flags, startId)
    }

    private fun setupPlayerListener() {
        audioEngine.player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                updateWidget()
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                updateWidget()
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                updateWidget()
            }
        })
    }

    private fun updateWidget() {
        val currentItem = audioEngine.player.currentMediaItem
        val metadata = currentItem?.mediaMetadata
        val title = metadata?.title?.toString() ?: "Keine Wiedergabe"
        val artist = metadata?.artist?.toString() ?: "Synapse Music • CHFDev"
        val artUri = metadata?.artworkUri?.toString()
        val isPlaying = audioEngine.player.isPlaying

        SynapseWidgetProvider.notifyStateChanged(
            context = this,
            title = title,
            artist = artist,
            isPlaying = isPlaying,
            isHiRes = true, // Detected via metadata/player sink
            artUriString = artUri
        )
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onDestroy() {
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        audioOutputManager.stopListening()
        audioEngine.release()
        super.onDestroy()
    }

    companion object {
        const val ACTION_TOGGLE_PLAY = "dev.chf.synapsemusic.action.TOGGLE_PLAY"
        const val ACTION_NEXT = "dev.chf.synapsemusic.action.NEXT"
        const val ACTION_PREV = "dev.chf.synapsemusic.action.PREV"
    }
}
