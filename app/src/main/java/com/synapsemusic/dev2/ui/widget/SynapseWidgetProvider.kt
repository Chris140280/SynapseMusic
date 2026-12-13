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
import android.os.Build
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
import com.synapsemusic.dev2.data.preferences.WidgetBackground
import com.synapsemusic.dev2.data.preferences.WidgetTextStyle
import com.synapsemusic.dev2.data.preferences.WidgetThemePreferences
import com.synapsemusic.dev2.player.AndroidAutoMediaHelper
import com.synapsemusic.dev2.player.MediaItemFactory
import com.synapsemusic.dev2.player.PlaybackService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

open class SynapseWidgetProvider : AppWidgetProvider() {

    /** Layout dieser Widget-Variante (4x1, 4x2, 2x2). */
    open fun widgetLayoutRes(): Int = R.layout.widget_miniplayer

    /** Nur die 4x2-Variante hat Fortschrittsbalken und Extra-Buttons. */
    private val hasExtendedControls: Boolean
        get() = widgetLayoutRes() == R.layout.widget_miniplayer_4x2

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        // Beim (Neu-)Erstellen des Widgets gespeicherten Wiedergabezustand rendern,
        // damit nicht dauerhaft "Keine Wiedergabe" steht.
        refreshFromSavedState(context, appWidgetIds)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        // Pro-Instanz-Theme-Overrides entfernen
        val prefs = WidgetThemePreferences(context)
        for (id in appWidgetIds) {
            prefs.clearForWidget(id)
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
            ACTION_SHUFFLE -> dispatchMediaCommand(context) { player ->
                player.shuffleModeEnabled = !player.shuffleModeEnabled
            }
            ACTION_REPEAT -> dispatchMediaCommand(context) { player ->
                player.repeatMode = when (player.repeatMode) {
                    Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                    Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                    else -> Player.REPEAT_MODE_OFF
                }
            }
            ACTION_LIKE -> dispatchMediaCommand(context) { player ->
                val trackId = AndroidAutoMediaHelper.extractTrackId(player.currentMediaItem?.mediaId)
                if (trackId != null && trackId > 0L) {
                    // Room-Zugriff nicht auf dem Main-Thread
                    CoroutineScope(Dispatchers.IO).launch {
                        val dao = SynapseApp.instance.database.trackDao()
                        val entity = dao.getTrackByIdSync(trackId)
                        if (entity != null) {
                            dao.setFavorite(trackId, !entity.isFavorite)
                        }
                    }
                }
            }
            ACTION_UPDATE_STATE -> {
                pushWidgetState(
                    context = context,
                    title = intent.getStringExtra(EXTRA_TITLE) ?: "Keine Wiedergabe",
                    artist = intent.getStringExtra(EXTRA_ARTIST) ?: "Synapse Music • CHFDev (Christian Franke)",
                    isPlaying = intent.getBooleanExtra(EXTRA_IS_PLAYING, false),
                    isHiRes = intent.getBooleanExtra(EXTRA_IS_HIRES, false),
                    artUriString = intent.getStringExtra(EXTRA_ART_URI),
                    positionMs = intent.getLongExtra(EXTRA_POSITION_MS, 0L),
                    durationMs = intent.getLongExtra(EXTRA_DURATION_MS, 0L),
                    shuffleEnabled = intent.getBooleanExtra(EXTRA_SHUFFLE, false),
                    repeatMode = intent.getIntExtra(EXTRA_REPEAT_MODE, Player.REPEAT_MODE_OFF),
                    isLiked = intent.getBooleanExtra(EXTRA_IS_LIKED, false),
                    includeArt = intent.getBooleanExtra(EXTRA_INCLUDE_ART, true)
                )
            }
            ACTION_REFRESH -> refreshFromSavedState(context)
        }
    }

    /**
     * Rendert alle Widgets dieser Variante mit dem zuletzt gespeicherten
     * Wiedergabezustand (z. B. nach Theme-Wechsel oder Widget-Neuanlage).
     */
    private fun refreshFromSavedState(context: Context, appWidgetIds: IntArray? = null) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val saved = PlaybackStatePreferences(context).loadState()
                val currentId = if (saved != null && saved.queueMediaIds.isNotEmpty()) {
                    saved.queueMediaIds.getOrNull(
                        saved.startIndex.coerceIn(0, saved.queueMediaIds.lastIndex)
                    )
                } else null
                val track = currentId?.toLongOrNull()
                    ?.let { SynapseApp.instance.database.trackDao().getTrackByIdSync(it) }
                if (track != null) {
                    pushWidgetState(
                        context = context,
                        title = track.title,
                        artist = track.artist,
                        isPlaying = false,
                        isHiRes = MediaItemFactory(context).isHiResTrack(track),
                        artUriString = track.albumArtUriString,
                        positionMs = saved?.positionMs ?: 0L,
                        durationMs = track.durationMs,
                        isLiked = track.isFavorite
                    )
                } else {
                    renderPlaceholders(context, appWidgetIds)
                }
            } catch (_: Exception) {
                renderPlaceholders(context, appWidgetIds)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun pushWidgetState(
        context: Context,
        title: String,
        artist: String,
        isPlaying: Boolean,
        isHiRes: Boolean,
        artUriString: String?,
        positionMs: Long = 0L,
        durationMs: Long = 0L,
        shuffleEnabled: Boolean = false,
        repeatMode: Int = Player.REPEAT_MODE_OFF,
        isLiked: Boolean = false,
        includeArt: Boolean = true
    ) {
        val appWidgetManager = AppWidgetManager.getInstance(context)
        val thisWidget = ComponentName(context, javaClass)
        val appWidgetIds = appWidgetManager.getAppWidgetIds(thisWidget)
        if (appWidgetIds.isEmpty()) return

        for (id in appWidgetIds) {
            val views = buildBaseRemoteViews(
                context, id, title, artist, isPlaying, isHiRes,
                positionMs, durationMs, shuffleEnabled, repeatMode, isLiked
            )
            // Ohne includeArt bleibt das bisherige Cover erhalten (z. B. bei Fortschritts-Updates)
            if (includeArt) {
                views.setImageViewResource(R.id.widget_album_art, R.drawable.ic_widget_default_art)
            }
            appWidgetManager.updateAppWidget(id, views)
        }

        if (includeArt && !artUriString.isNullOrBlank()) {
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val bitmap = loadSampledBitmap(context, artUriString, 256)
                    if (bitmap != null) {
                        for (id in appWidgetIds) {
                            val updatedViews = buildBaseRemoteViews(
                                context, id, title, artist, isPlaying, isHiRes,
                                positionMs, durationMs, shuffleEnabled, repeatMode, isLiked
                            )
                            updatedViews.setImageViewBitmap(R.id.widget_album_art, bitmap)
                            appWidgetManager.updateAppWidget(id, updatedViews)
                        }
                    }
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun renderPlaceholders(context: Context, appWidgetIds: IntArray? = null) {
        val appWidgetManager = AppWidgetManager.getInstance(context)
        val thisWidget = ComponentName(context, javaClass)
        val ids = appWidgetIds ?: appWidgetManager.getAppWidgetIds(thisWidget)
        for (id in ids) {
            val views = buildBaseRemoteViews(
                context = context,
                appWidgetId = id,
                title = "Keine Wiedergabe",
                artist = "Synapse Music • CHFDev (Christian Franke)",
                isPlaying = false,
                isHiRes = false,
                positionMs = 0L,
                durationMs = 0L,
                shuffleEnabled = false,
                repeatMode = Player.REPEAT_MODE_OFF,
                isLiked = false
            )
            views.setImageViewResource(R.id.widget_album_art, R.drawable.ic_widget_default_art)
            appWidgetManager.updateAppWidget(id, views)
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
        appWidgetId: Int,
        title: String,
        artist: String,
        isPlaying: Boolean,
        isHiRes: Boolean,
        positionMs: Long,
        durationMs: Long,
        shuffleEnabled: Boolean,
        repeatMode: Int,
        isLiked: Boolean
    ): RemoteViews {
        val views = RemoteViews(context.packageName, widgetLayoutRes())
        views.setTextViewText(R.id.widget_title, title)
        views.setTextViewText(R.id.widget_artist, artist)
        views.setViewVisibility(R.id.widget_hires_badge, if (isHiRes) View.VISIBLE else View.GONE)
        views.setImageViewResource(
            R.id.widget_btn_play_pause,
            if (isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play
        )
        applyTheme(context, views, appWidgetId)
        applyProgress(views, positionMs, durationMs)
        applyExtendedControls(views, shuffleEnabled, repeatMode, isLiked)
        setupClickIntents(context, views, javaClass)
        return views
    }

    private fun applyTheme(context: Context, views: RemoteViews, appWidgetId: Int) {
        val theme = WidgetThemePreferences(context).themeForWidget(appWidgetId)

        val bgRes = when (theme.background) {
            WidgetBackground.OPAQUE -> R.drawable.widget_background
            WidgetBackground.SEMI_TRANSPARENT -> R.drawable.widget_background_semi
            WidgetBackground.TRANSPARENT -> android.R.color.transparent
            WidgetBackground.LIGHT -> R.drawable.widget_background_light
        }
        views.setInt(R.id.widget_container, "setBackgroundResource", bgRes)

        // Textfarben immer explizit setzen, damit beim Theme-Wechsel nichts hängen bleibt
        val darkText = theme.textStyle == WidgetTextStyle.DARK_TEXT
        val titleColor = if (darkText) 0xFF1C1C26.toInt() else 0xFFFFFFFF.toInt()
        val artistColor = if (darkText) 0xFF4B5563.toInt() else 0xFF9CA3AF.toInt()
        val iconColor = if (darkText) 0xFF1C1C26.toInt() else 0xFFE0E0E6.toInt()
        views.setTextColor(R.id.widget_title, titleColor)
        views.setTextColor(R.id.widget_artist, artistColor)
        views.setInt(R.id.widget_btn_prev, "setColorFilter", iconColor)
        views.setInt(R.id.widget_btn_next, "setColorFilter", iconColor)

        // Gerundetes Cover: clipToOutline beschneidet das Bild am runden Hintergrund (API 31+)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            views.setBoolean(R.id.widget_album_art, "setClipToOutline", true)
        }
    }

    private fun applyProgress(views: RemoteViews, positionMs: Long, durationMs: Long) {
        if (!hasExtendedControls) return
        if (durationMs > 0L) {
            val percent = (positionMs.coerceIn(0L, durationMs) * 100 / durationMs).toInt()
            views.setViewVisibility(R.id.widget_progress, View.VISIBLE)
            views.setProgressBar(R.id.widget_progress, 100, percent, false)
        } else {
            views.setViewVisibility(R.id.widget_progress, View.GONE)
        }
    }

    private fun applyExtendedControls(
        views: RemoteViews,
        shuffleEnabled: Boolean,
        repeatMode: Int,
        isLiked: Boolean
    ) {
        if (!hasExtendedControls) return
        val accent = 0xFF9D85FF.toInt()

        views.setImageViewResource(R.id.widget_btn_shuffle, R.drawable.ic_widget_shuffle)
        views.setInt(
            R.id.widget_btn_shuffle, "setColorFilter",
            if (shuffleEnabled) accent else 0xFFE0E0E6.toInt()
        )
        views.setImageViewResource(
            R.id.widget_btn_repeat,
            if (repeatMode == Player.REPEAT_MODE_ONE) R.drawable.ic_widget_repeat_one else R.drawable.ic_widget_repeat
        )
        views.setInt(
            R.id.widget_btn_repeat, "setColorFilter",
            if (repeatMode != Player.REPEAT_MODE_OFF) accent else 0xFFE0E0E6.toInt()
        )
        views.setImageViewResource(
            R.id.widget_btn_like,
            if (isLiked) R.drawable.ic_widget_like_filled else R.drawable.ic_widget_like
        )
        views.setInt(
            R.id.widget_btn_like, "setColorFilter",
            if (isLiked) 0xFFFF5C8A.toInt() else 0xFFE0E0E6.toInt()
        )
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
        const val ACTION_SHUFFLE = "com.synapsemusic.dev2.widget.ACTION_SHUFFLE"
        const val ACTION_REPEAT = "com.synapsemusic.dev2.widget.ACTION_REPEAT"
        const val ACTION_LIKE = "com.synapsemusic.dev2.widget.ACTION_LIKE"
        const val ACTION_UPDATE_STATE = "com.synapsemusic.dev2.widget.ACTION_UPDATE_STATE"
        const val ACTION_REFRESH = "com.synapsemusic.dev2.widget.ACTION_REFRESH"

        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_ARTIST = "extra_artist"
        const val EXTRA_IS_PLAYING = "extra_is_playing"
        const val EXTRA_IS_HIRES = "extra_is_hires"
        const val EXTRA_ART_URI = "extra_art_uri"
        const val EXTRA_POSITION_MS = "extra_position_ms"
        const val EXTRA_DURATION_MS = "extra_duration_ms"
        const val EXTRA_SHUFFLE = "extra_shuffle"
        const val EXTRA_REPEAT_MODE = "extra_repeat_mode"
        const val EXTRA_IS_LIKED = "extra_is_liked"
        const val EXTRA_INCLUDE_ART = "extra_include_art"

        /** Alle registrierten Widget-Varianten (4x1, 4x2, 2x2). */
        val PROVIDER_CLASSES: List<Class<out SynapseWidgetProvider>> = listOf(
            SynapseWidgetProvider::class.java,
            SynapseWidgetProvider4x2::class.java,
            SynapseWidgetProvider2x2::class.java
        )

        private fun setupClickIntents(
            context: Context,
            views: RemoteViews,
            providerClass: Class<out SynapseWidgetProvider>
        ) {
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

            val playPauseIntent = Intent(context, providerClass).apply {
                action = ACTION_PLAY_PAUSE
            }
            val pendingPlayPause = PendingIntent.getBroadcast(
                context,
                1,
                playPauseIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_btn_play_pause, pendingPlayPause)

            val nextIntent = Intent(context, providerClass).apply {
                action = ACTION_NEXT
            }
            val pendingNext = PendingIntent.getBroadcast(
                context,
                2,
                nextIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_btn_next, pendingNext)

            val prevIntent = Intent(context, providerClass).apply {
                action = ACTION_PREV
            }
            val pendingPrev = PendingIntent.getBroadcast(
                context,
                3,
                prevIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_btn_prev, pendingPrev)

            // Extra-Buttons nur in der 4x2-Variante
            if (views.layoutId == R.layout.widget_miniplayer_4x2) {
                val shuffleIntent = Intent(context, providerClass).apply { action = ACTION_SHUFFLE }
                views.setOnClickPendingIntent(
                    R.id.widget_btn_shuffle,
                    PendingIntent.getBroadcast(
                        context, 4, shuffleIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                )
                val repeatIntent = Intent(context, providerClass).apply { action = ACTION_REPEAT }
                views.setOnClickPendingIntent(
                    R.id.widget_btn_repeat,
                    PendingIntent.getBroadcast(
                        context, 5, repeatIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                )
                val likeIntent = Intent(context, providerClass).apply { action = ACTION_LIKE }
                views.setOnClickPendingIntent(
                    R.id.widget_btn_like,
                    PendingIntent.getBroadcast(
                        context, 6, likeIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                )
            }
        }

        fun notifyStateChanged(
            context: Context,
            title: String,
            artist: String,
            isPlaying: Boolean,
            isHiRes: Boolean,
            artUriString: String?,
            positionMs: Long = 0L,
            durationMs: Long = 0L,
            shuffleEnabled: Boolean = false,
            repeatMode: Int = Player.REPEAT_MODE_OFF,
            isLiked: Boolean = false,
            includeArt: Boolean = true
        ) {
            for (providerClass in PROVIDER_CLASSES) {
                val intent = Intent(context, providerClass).apply {
                    action = ACTION_UPDATE_STATE
                    putExtra(EXTRA_TITLE, title)
                    putExtra(EXTRA_ARTIST, artist)
                    putExtra(EXTRA_IS_PLAYING, isPlaying)
                    putExtra(EXTRA_IS_HIRES, isHiRes)
                    putExtra(EXTRA_ART_URI, artUriString)
                    putExtra(EXTRA_POSITION_MS, positionMs)
                    putExtra(EXTRA_DURATION_MS, durationMs)
                    putExtra(EXTRA_SHUFFLE, shuffleEnabled)
                    putExtra(EXTRA_REPEAT_MODE, repeatMode)
                    putExtra(EXTRA_IS_LIKED, isLiked)
                    putExtra(EXTRA_INCLUDE_ART, includeArt)
                }
                context.sendBroadcast(intent)
            }
        }

        /** Rendert alle platzierten Widgets neu (z. B. nach Theme-Wechsel). */
        fun refreshAllWidgets(context: Context) {
            for (providerClass in PROVIDER_CLASSES) {
                val intent = Intent(context, providerClass).apply {
                    action = ACTION_REFRESH
                }
                context.sendBroadcast(intent)
            }
        }
    }
}
