package dev.chf.synapsemusic.ui.widget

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
import dev.chf.synapsemusic.MainActivity
import dev.chf.synapsemusic.R
import dev.chf.synapsemusic.player.PlaybackService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class SynapseWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (appWidgetId in appWidgetIds) {
            updateAppWidget(context, appWidgetManager, appWidgetId)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)

        when (intent.action) {
            ACTION_PLAY_PAUSE -> {
                sendServiceAction(context, PlaybackService.ACTION_TOGGLE_PLAY)
            }
            ACTION_NEXT -> {
                sendServiceAction(context, PlaybackService.ACTION_NEXT)
            }
            ACTION_PREV -> {
                sendServiceAction(context, PlaybackService.ACTION_PREV)
            }
            ACTION_UPDATE_STATE -> {
                val title = intent.getStringExtra(EXTRA_TITLE) ?: "Keine Wiedergabe"
                val artist = intent.getStringExtra(EXTRA_ARTIST) ?: "Synapse Music • CHFDev (Christian Franke)"
                val isPlaying = intent.getBooleanExtra(EXTRA_IS_PLAYING, false)
                val isHiRes = intent.getBooleanExtra(EXTRA_IS_HIRES, false)
                val artUriString = intent.getStringExtra(EXTRA_ART_URI)

                val appWidgetManager = AppWidgetManager.getInstance(context)
                val thisWidget = ComponentName(context, SynapseWidgetProvider::class.java)
                val appWidgetIds = appWidgetManager.getAppWidgetIds(thisWidget)

                for (id in appWidgetIds) {
                    val views = RemoteViews(context.packageName, R.layout.widget_miniplayer)
                    views.setTextViewText(R.id.widget_title, title)
                    views.setTextViewText(R.id.widget_artist, artist)
                    views.setViewVisibility(R.id.widget_hires_badge, if (isHiRes) View.VISIBLE else View.GONE)
                    views.setImageViewResource(
                        R.id.widget_btn_play_pause,
                        if (isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play
                    )

                    // Load artwork in background if available
                    if (!artUriString.isNullOrEmpty()) {
                        CoroutineScope(Dispatchers.IO).launch {
                            try {
                                val uri = Uri.parse(artUriString)
                                context.contentResolver.openInputStream(uri)?.use { stream ->
                                    val bitmap = BitmapFactory.decodeStream(stream)
                                    views.setImageViewBitmap(R.id.widget_album_art, bitmap)
                                    appWidgetManager.updateAppWidget(id, views)
                                }
                            } catch (_: Exception) {
                                views.setImageViewResource(R.id.widget_album_art, R.drawable.ic_widget_default_art)
                                appWidgetManager.updateAppWidget(id, views)
                            }
                        }
                    } else {
                        views.setImageViewResource(R.id.widget_album_art, R.drawable.ic_widget_default_art)
                    }

                    setupClickIntents(context, views)
                    appWidgetManager.updateAppWidget(id, views)
                }
            }
        }
    }

    private fun sendServiceAction(context: Context, action: String) {
        val serviceIntent = Intent(context, PlaybackService::class.java).apply {
            this.action = action
        }
        try {
            context.startService(serviceIntent)
        } catch (_: Exception) {}
    }

    companion object {
        const val ACTION_PLAY_PAUSE = "dev.chf.synapsemusic.widget.ACTION_PLAY_PAUSE"
        const val ACTION_NEXT = "dev.chf.synapsemusic.widget.ACTION_NEXT"
        const val ACTION_PREV = "dev.chf.synapsemusic.widget.ACTION_PREV"
        const val ACTION_UPDATE_STATE = "dev.chf.synapsemusic.widget.ACTION_UPDATE_STATE"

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
            // Container click opens MainActivity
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

            // Play / Pause PendingIntent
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

            // Next PendingIntent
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

            // Prev PendingIntent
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
