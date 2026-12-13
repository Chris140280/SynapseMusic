package com.synapsemusic.dev2.ui.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.view.View
import android.widget.RemoteViews
import androidx.core.net.toUri
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.MoreExecutors
import com.synapsemusic.dev2.MainActivity
import com.synapsemusic.dev2.R
import com.synapsemusic.dev2.SynapseApp
import com.synapsemusic.dev2.data.preferences.PlaybackStatePreferences
import com.synapsemusic.dev2.player.MediaItemFactory
import com.synapsemusic.dev2.player.PlaybackService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

class SynapseWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        // Beim (Neu-)Erstellen des Widgets gespeicherten Wiedergabezustand rendern,
        // damit nicht dauerhaft "Keine Wiedergabe" steht.
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val saved = PlaybackStatePreferences(context).loadState()
                val currentId = saved?.queueMediaIds?.getOrNull(
                    saved.startIndex.coerceIn(0, saved.queueMediaIds.lastIndex)
                )
                val track = currentId?.toLongOrNull()
                    ?.let { SynapseApp.instance.database.trackDao().getTrackByIdSync(it) }
                if (track != null) {
                    pushWidgetState(
                        context = context,
                        title = track.title,
                        artist = track.artist,
                        isPlaying = false,
                        isHiRes = MediaItemFactory(context).isHiResTrack(track),
                        artUriString = track.albumArtUriString
                    )
                } else {
                    for (appWidgetId in appWidgetIds) {
                        updateAppWidget(context, appWidgetManager, appWidgetId)
                    }
                }
            } catch (_: Exception) {
                for (appWidgetId in appWidgetIds) {
                    updateAppWidget(context, appWidgetManager, appWidgetId)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)

        when (intent.action) {
            ACTION_PLAY_PAUSE -> dispatchMediaCommand(context) { player ->
                if (player.isPlaying) {
                    player.pause()
                } else {
                    if (player.playbackState == Player.STATE_IDLE) {
                        player.prepare()
                    }
                    player.play()
                }
            }
            ACTION_NEXT -> dispatchMediaCommand(context) { player ->
                if (player.hasNextMediaItem()) {
                    player.seekToNextMediaItem()
                }
            }
            ACTION_PREV -> dispatchMediaCommand(context) { player ->
                if (player.hasPreviousMediaItem()) {
                    player.seekToPreviousMediaItem()
                }
            }
            ACTION_UPDATE_STATE -> {
                pushWidgetState(
                    context = context,
                    title = intent.getStringExtra(EXTRA_TITLE) ?: "Keine Wiedergabe",
                    artist = intent.getStringExtra(EXTRA_ARTIST) ?: "Synapse Music • CHFDev (Christian Franke)",
                    isPlaying = intent.getBooleanExtra(EXTRA_IS_PLAYING, false),
                    isHiRes = intent.getBooleanExtra(EXTRA_IS_HIRES, false),
                    artUriString = intent.getStringExtra(EXTRA_ART_URI)
                )
            }
        }
    }

    private fun pushWidgetState(
        context: Context,
        title: String,
        artist: String,
        isPlaying: Boolean,
        isHiRes: Boolean,
        artUriString: String?
    ) {
        val appWidgetManager = AppWidgetManager.getInstance(context)
        val thisWidget = ComponentName(context, SynapseWidgetProvider::class.java)
        val appWidgetIds = appWidgetManager.getAppWidgetIds(thisWidget)
        if (appWidgetIds.isEmpty()) return

        for (id in appWidgetIds) {
            val views = buildBaseRemoteViews(context, title, artist, isPlaying, isHiRes)
            views.setImageViewResource(R.id.widget_album_art, R.drawable.ic_widget_default_art)
            appWidgetManager.updateAppWidget(id, views)
        }

        if (!artUriString.isNullOrBlank()) {
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val bitmap = loadSampledBitmap(context, artUriString, 256)
                    if (bitmap != null) {
                        for (id in appWidgetIds) {
                            val updatedViews = buildBaseRemoteViews(context, title, artist, isPlaying, isHiRes)
                            updatedViews.setImageViewBitmap(R.id.widget_album_art, bitmap)
                            appWidgetManager.updateAppWidget(id, updatedViews)
                        }
                    }
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun dispatchMediaCommand(context: Context, action: (MediaController) -> Unit) {
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        val sessionToken = SessionToken(appContext, ComponentName(appContext, PlaybackService::class.java))
        val future = MediaController.Builder(appContext, sessionToken).buildAsync()
        future.addListener({
            try {
                val controller = future.get()
                action(controller)
            } catch (_: Exception) {
            } finally {
                MediaController.releaseFuture(future)
                pendingResult.finish()
            }
        }, MoreExecutors.directExecutor())
    }

    private fun buildBaseRemoteViews(
        context: Context,
        title: String,
        artist: String,
        isPlaying: Boolean,
        isHiRes: Boolean
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_miniplayer)
        views.setTextViewText(R.id.widget_title, title)
        views.setTextViewText(R.id.widget_artist, artist)
        views.setViewVisibility(R.id.widget_hires_badge, if (isHiRes) View.VISIBLE else View.GONE)
        views.setImageViewResource(
            R.id.widget_btn_play_pause,
            if (isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play
        )
        setupClickIntents(context, views)
        return views
    }

    private fun loadSampledBitmap(context: Context, uriString: String, maxSizePx: Int): Bitmap? {
        val bytes = if (uriString.startsWith("http://", ignoreCase = true) ||
            uriString.startsWith("https://", ignoreCase = true)
        ) {
            val conn = (URL(uriString).openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
                instanceFollowRedirects = true
            }
            if (conn.responseCode != HttpURLConnection.HTTP_OK) return null
            conn.inputStream.use { input ->
                val baos = ByteArrayOutputStream()
                input.copyTo(baos)
                baos.toByteArray()
            }
        } else if (uriString.startsWith("file://", ignoreCase = true)) {
            val file = java.io.File(uriString.toUri().path ?: "")
            if (!file.exists()) return null
            file.readBytes()
        } else {
            val uri: Uri = uriString.toUri()
            context.contentResolver.openInputStream(uri)?.use { input ->
                val baos = ByteArrayOutputStream()
                input.copyTo(baos)
                baos.toByteArray()
            } ?: return null
        }

        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, boundsOpts)
        val sampleSize = calculateInSampleSize(boundsOpts.outWidth, boundsOpts.outHeight, maxSizePx, maxSizePx)

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
    }

    private fun calculateInSampleSize(width: Int, height: Int, reqWidth: Int, reqHeight: Int): Int {
        var inSampleSize = 1
        if (height > reqHeight || width > reqWidth) {
            val halfHeight = height / 2
            val halfWidth = width / 2
            while ((halfHeight / inSampleSize) >= reqHeight && (halfWidth / inSampleSize) >= reqWidth) {
                inSampleSize *= 2
            }
        }
        return inSampleSize
    }

    companion object {
        const val ACTION_PLAY_PAUSE = "com.synapsemusic.dev2.widget.ACTION_PLAY_PAUSE"
        const val ACTION_NEXT = "com.synapsemusic.dev2.widget.ACTION_NEXT"
        const val ACTION_PREV = "com.synapsemusic.dev2.widget.ACTION_PREV"
        const val ACTION_UPDATE_STATE = "com.synapsemusic.dev2.widget.ACTION_UPDATE_STATE"

        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_ARTIST = "extra_artist"
        const val EXTRA_IS_PLAYING = "extra_is_playing"
        const val EXTRA_IS_HIRES = "extra_is_hires"
        const val EXTRA_ART_URI = "extra_art_uri"

        fun updateAppWidget(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int) {
            val views = RemoteViews(context.packageName, R.layout.widget_miniplayer)
            setupClickIntents(context, views)
            appWidgetManager.updateAppWidget(appWidgetId, views)
        }

        private fun setupClickIntents(context: Context, views: RemoteViews) {
            val appIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingAppIntent = PendingIntent.getActivity(
                context,
                0,
                appIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_container, pendingAppIntent)

            val playPauseIntent = Intent(context, SynapseWidgetProvider::class.java).apply {
                action = ACTION_PLAY_PAUSE
            }
            val pendingPlayPause = PendingIntent.getBroadcast(
                context,
                1,
                playPauseIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_btn_play_pause, pendingPlayPause)

            val nextIntent = Intent(context, SynapseWidgetProvider::class.java).apply {
                action = ACTION_NEXT
            }
            val pendingNext = PendingIntent.getBroadcast(
                context,
                2,
                nextIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_btn_next, pendingNext)

            val prevIntent = Intent(context, SynapseWidgetProvider::class.java).apply {
                action = ACTION_PREV
            }
            val pendingPrev = PendingIntent.getBroadcast(
                context,
                3,
                prevIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_btn_prev, pendingPrev)
        }

        fun notifyStateChanged(
            context: Context,
            title: String,
            artist: String,
            isPlaying: Boolean,
            isHiRes: Boolean,
            artUriString: String?
        ) {
            val intent = Intent(context, SynapseWidgetProvider::class.java).apply {
                action = ACTION_UPDATE_STATE
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_ARTIST, artist)
                putExtra(EXTRA_IS_PLAYING, isPlaying)
                putExtra(EXTRA_IS_HIRES, isHiRes)
                putExtra(EXTRA_ART_URI, artUriString)
            }
            context.sendBroadcast(intent)
        }
    }
}
