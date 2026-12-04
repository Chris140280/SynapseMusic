package com.synapsemusic.dev2.player

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.annotation.DrawableRes
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.CommandButton
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaConstants
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import com.synapsemusic.dev2.MainActivity
import com.synapsemusic.dev2.R
import com.synapsemusic.dev2.SynapseApp
import com.synapsemusic.dev2.data.db.RadioStationDao
import com.synapsemusic.dev2.data.db.RadioStationEntity
import com.synapsemusic.dev2.data.db.TrackDao
import com.synapsemusic.dev2.data.db.TrackEntity
import com.synapsemusic.dev2.data.network.RadioBrowserApi
import com.synapsemusic.dev2.data.preferences.PlaybackStatePreferences
import com.synapsemusic.dev2.model.ParametricEqConfig
import com.synapsemusic.dev2.ui.widget.SynapseWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

@OptIn(UnstableApi::class)
class PlaybackService : MediaLibraryService() {

    private var mediaLibrarySession: MediaLibrarySession? = null
    lateinit var audioEngine: HiResAudioEngine
        private set
    lateinit var audioOutputManager: AudioOutputManager
        private set

    private val serviceScope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
    private val playbackStatePrefs by lazy { PlaybackStatePreferences(this) }
    private val radioApi by lazy { RadioBrowserApi() }

    /** Zwischenspeicher für dynamisch geladene Top-Radiosender (falls noch keine Favoriten existieren). */
    private val transientRadioStations = ConcurrentHashMap<String, RadioStationEntity>()
    private var lastCountedTrackId: Long? = null

    private val trackDao: TrackDao by lazy {
        SynapseApp.instance.database.trackDao()
    }

    private val radioStationDao: RadioStationDao by lazy {
        SynapseApp.instance.database.radioStationDao()
    }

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

        val sessionCallback = object : MediaLibrarySession.Callback {
            override fun onConnect(
                session: MediaSession,
                controller: MediaSession.ControllerInfo
            ): MediaSession.ConnectionResult {
                val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS
                    .buildUpon()
                    .add(SessionCommand(COMMAND_APPLY_PARAMETRIC_EQ, Bundle.EMPTY))
                    .add(SessionCommand(COMMAND_RELOAD_EQ, Bundle.EMPTY))
                    .add(SessionCommand(COMMAND_SET_AUDIO_OFFLOAD, Bundle.EMPTY))
                    .add(SessionCommand(COMMAND_TOGGLE_FAVORITE, Bundle.EMPTY))
                    .add(SessionCommand(COMMAND_TOGGLE_SHUFFLE, Bundle.EMPTY))
                    .add(SessionCommand(COMMAND_CYCLE_REPEAT, Bundle.EMPTY))
                    .build()

                val builder = MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                    .setAvailableSessionCommands(sessionCommands)

                if (session.isAutoCompanionController(controller) ||
                    session.isMediaNotificationController(controller) ||
                    controller.packageName == ANDROID_AUTO_PACKAGE
                ) {
                    builder.setMediaButtonPreferences(buildCarMediaButtonPreferences(isCurrentFavorite = false))
                }

                return builder.build()
            }

            override fun onPostConnect(session: MediaSession, controller: MediaSession.ControllerInfo) {
                super.onPostConnect(session, controller)
                refreshCarMediaButtonPreferences()
            }

            override fun onCustomCommand(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
                customCommand: SessionCommand,
                args: Bundle
            ): ListenableFuture<SessionResult> {
                when (customCommand.customAction) {
                    COMMAND_APPLY_PARAMETRIC_EQ -> {
                        val config = ParametricEqConfig.fromBundle(args)
                        audioEngine.applyParametricEqConfig(config)
                    }
                    COMMAND_RELOAD_EQ -> {
                        audioEngine.reloadParametricEqFromPrefs()
                    }
                    COMMAND_SET_AUDIO_OFFLOAD -> {
                        val enabled = args.getBoolean("enabled", false)
                        audioEngine.setAudioOffloadEnabled(enabled)
                    }
                    COMMAND_TOGGLE_FAVORITE -> {
                        toggleCurrentItemFavorite()
                    }
                    COMMAND_TOGGLE_SHUFFLE -> {
                        audioEngine.player.shuffleModeEnabled = !audioEngine.player.shuffleModeEnabled
                        refreshCarMediaButtonPreferences()
                        saveCurrentPlaybackState()
                    }
                    COMMAND_CYCLE_REPEAT -> {
                        val nextMode = when (audioEngine.player.repeatMode) {
                            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                            else -> Player.REPEAT_MODE_OFF
                        }
                        audioEngine.player.repeatMode = nextMode
                        refreshCarMediaButtonPreferences()
                        saveCurrentPlaybackState()
                    }
                }
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }

            override fun onGetLibraryRoot(
                session: MediaLibrarySession,
                controller: MediaSession.ControllerInfo,
                params: LibraryParams?
            ): ListenableFuture<LibraryResult<MediaItem>> {
                val rootExtras = Bundle().apply {
                    putInt(
                        MediaConstants.EXTRAS_KEY_CONTENT_STYLE_BROWSABLE,
                        MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM
                    )
                    putInt(
                        MediaConstants.EXTRAS_KEY_CONTENT_STYLE_PLAYABLE,
                        MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM
                    )
                    putBoolean("android.media.browse.SEARCH_SUPPORTED", true)
                }
                val rootItem = createRootMediaItem()
                val responseParams = LibraryParams.Builder()
                    .setExtras(rootExtras)
                    .setOffline(params?.isOffline == true)
                    .setRecent(params?.isRecent == true)
                    .setSuggested(params?.isSuggested == true)
                    .build()
                return Futures.immediateFuture(LibraryResult.ofItem(rootItem, responseParams))
            }

            override fun onGetChildren(
                session: MediaLibrarySession,
                controller: MediaSession.ControllerInfo,
                parentId: String,
                page: Int,
                pageSize: Int,
                params: LibraryParams?
            ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
                val future = SettableFuture.create<LibraryResult<ImmutableList<MediaItem>>>()
                serviceScope.launch(Dispatchers.IO) {
                    try {
                        val allItems = getMediaItemsForParent(parentId, params)
                        val pagedItems = AndroidAutoMediaHelper.paginate(allItems, page, pageSize)
                        future.set(LibraryResult.ofItemList(pagedItems, params))
                    } catch (_: Exception) {
                        future.set(LibraryResult.ofError(SessionError.ERROR_UNKNOWN))
                    }
                }
                return future
            }

            override fun onGetItem(
                session: MediaLibrarySession,
                controller: MediaSession.ControllerInfo,
                mediaId: String
            ): ListenableFuture<LibraryResult<MediaItem>> {
                val future = SettableFuture.create<LibraryResult<MediaItem>>()
                serviceScope.launch(Dispatchers.IO) {
                    try {
                        val item = getSingleMediaItem(mediaId)
                        if (item != null) {
                            future.set(LibraryResult.ofItem(item, null))
                        } else {
                            future.set(LibraryResult.ofError(SessionError.ERROR_BAD_VALUE))
                        }
                    } catch (_: Exception) {
                        future.set(LibraryResult.ofError(SessionError.ERROR_UNKNOWN))
                    }
                }
                return future
            }

            override fun onAddMediaItems(
                mediaSession: MediaSession,
                controller: MediaSession.ControllerInfo,
                mediaItems: MutableList<MediaItem>
            ): ListenableFuture<List<MediaItem>> {
                val future = SettableFuture.create<List<MediaItem>>()
                serviceScope.launch(Dispatchers.IO) {
                    try {
                        val resolvedList = mutableListOf<MediaItem>()
                        for (item in mediaItems) {
                            resolvedList.addAll(resolvePlayableMediaItems(item).items)
                        }
                        future.set(resolvedList)
                    } catch (_: Exception) {
                        future.set(emptyList())
                    }
                }
                return future
            }

            override fun onSetMediaItems(
                mediaSession: MediaSession,
                controller: MediaSession.ControllerInfo,
                mediaItems: MutableList<MediaItem>,
                startIndex: Int,
                startPositionMs: Long
            ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
                if (mediaItems.isNotEmpty() && mediaItems.all { it.localConfiguration?.uri != null }) {
                    val safeIndex = if (startIndex == C.INDEX_UNSET) 0 else startIndex.coerceIn(0, mediaItems.lastIndex)
                    val safePos = if (startPositionMs == C.TIME_UNSET) 0L else startPositionMs.coerceAtLeast(0L)
                    return Futures.immediateFuture(
                        MediaSession.MediaItemsWithStartPosition(mediaItems, safeIndex, safePos)
                    )
                }

                val future = SettableFuture.create<MediaSession.MediaItemsWithStartPosition>()
                serviceScope.launch(Dispatchers.IO) {
                    try {
                        if (mediaItems.size == 1) {
                            val resolved = resolvePlayableMediaItems(mediaItems.first())
                            val finalPos = if (startPositionMs == C.TIME_UNSET) 0L else startPositionMs.coerceAtLeast(0L)
                            future.set(
                                MediaSession.MediaItemsWithStartPosition(
                                    resolved.items,
                                    resolved.startIndex,
                                    finalPos
                                )
                            )
                        } else {
                            val combined = mutableListOf<MediaItem>()
                            for (item in mediaItems) {
                                combined.addAll(resolvePlayableMediaItems(item).items)
                            }
                            val safeIndex = if (combined.isEmpty() || startIndex == C.INDEX_UNSET) 0
                            else startIndex.coerceIn(0, combined.lastIndex)
                            val finalPos = if (startPositionMs == C.TIME_UNSET) 0L else startPositionMs.coerceAtLeast(0L)
                            future.set(
                                MediaSession.MediaItemsWithStartPosition(combined, safeIndex, finalPos)
                            )
                        }
                    } catch (e: Exception) {
                        future.setException(e)
                    }
                }
                return future
            }

            override fun onPlaybackResumption(
                mediaSession: MediaSession,
                controller: MediaSession.ControllerInfo
            ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
                val future = SettableFuture.create<MediaSession.MediaItemsWithStartPosition>()
                serviceScope.launch(Dispatchers.IO) {
                    try {
                        val saved = playbackStatePrefs.loadState()
                        val resolvedItems = mutableListOf<MediaItem>()
                        var mappedStartIndex = 0

                        if (saved != null) {
                            saved.queueMediaIds.forEachIndexed { originalIdx, savedId ->
                                val resolved = resolveSavedItem(savedId)
                                if (resolved != null) {
                                    if (originalIdx == saved.startIndex) {
                                        mappedStartIndex = resolvedItems.size
                                    }
                                    resolvedItems.add(resolved)
                                }
                            }
                        }

                        if (resolvedItems.isEmpty()) {
                            val fallbackTracks = trackDao.getFavoriteTracksSync()
                                .ifEmpty { trackDao.getAllTracksSync() }
                                .take(50)
                            resolvedItems.addAll(fallbackTracks.map { it.toPlayableMediaItem() })
                            mappedStartIndex = 0
                        }

                        if (resolvedItems.isEmpty()) {
                            future.setException(UnsupportedOperationException("Keine Titel zum Fortsetzen vorhanden"))
                        } else {
                            if (saved != null) {
                                withContext(Dispatchers.Main) {
                                    audioEngine.player.shuffleModeEnabled = saved.shuffleEnabled
                                    audioEngine.player.repeatMode = saved.repeatMode
                                }
                            }
                            val pos = if (saved != null && resolvedItems.getOrNull(mappedStartIndex)?.mediaId?.startsWith(BROWSE_RADIO_PREFIX) != true) {
                                saved.positionMs
                            } else {
                                0L
                            }
                            future.set(
                                MediaSession.MediaItemsWithStartPosition(
                                    resolvedItems,
                                    mappedStartIndex.coerceIn(0, resolvedItems.lastIndex),
                                    pos
                                )
                            )
                        }
                    } catch (e: Exception) {
                        future.setException(e)
                    }
                }
                return future
            }

            override fun onSearch(
                session: MediaLibrarySession,
                controller: MediaSession.ControllerInfo,
                query: String,
                params: LibraryParams?
            ): ListenableFuture<LibraryResult<Void>> {
                val future = SettableFuture.create<LibraryResult<Void>>()
                serviceScope.launch(Dispatchers.IO) {
                    try {
                        val total = searchLibraryItems(query).size
                        session.notifySearchResultChanged(controller, query, total, params)
                        future.set(LibraryResult.ofVoid(params))
                    } catch (_: Exception) {
                        future.set(LibraryResult.ofError(SessionError.ERROR_UNKNOWN))
                    }
                }
                return future
            }

            override fun onGetSearchResult(
                session: MediaLibrarySession,
                controller: MediaSession.ControllerInfo,
                query: String,
                page: Int,
                pageSize: Int,
                params: LibraryParams?
            ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
                val future = SettableFuture.create<LibraryResult<ImmutableList<MediaItem>>>()
                serviceScope.launch(Dispatchers.IO) {
                    try {
                        val allResults = searchLibraryItems(query)
                        val paged = AndroidAutoMediaHelper.paginate(allResults, page, pageSize)
                        future.set(LibraryResult.ofItemList(paged, params))
                    } catch (_: Exception) {
                        future.set(LibraryResult.ofError(SessionError.ERROR_UNKNOWN))
                    }
                }
                return future
            }
        }

        mediaLibrarySession = MediaLibrarySession.Builder(this, audioEngine.player, sessionCallback)
            .setSessionActivity(sessionActivityPendingIntent)
            .build()

        audioOutputManager.startListening(
            onBecomingNoisy = {
                if (SynapseApp.instance.repository.pauseOnUnplug.value) {
                    audioEngine.player.pause()
                }
            }
        )

        setupPlayerListener()
    }

    private fun createRootMediaItem(): MediaItem {
        return MediaItem.Builder()
            .setMediaId(BROWSE_ROOT_ID)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle("Synapse Music")
                    .setIsBrowsable(true)
                    .setIsPlayable(false)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                    .build()
            )
            .build()
    }

    private suspend fun getMediaItemsForParent(
        parentId: String,
        params: LibraryParams?
    ): List<MediaItem> {
        return when {
            parentId == BROWSE_ROOT_ID -> {
                val allTracks = trackDao.getAllTracksSync()
                val favCount = allTracks.count { it.isFavorite }
                val albumCount = allTracks.asSequence().map { it.albumId }.distinct().count()
                val artistCount = allTracks.asSequence().map { it.artist }.distinct().count()
                val radioCount = radioStationDao.getAllFavoritesSync().size

                val rootTabs = listOf(
                    createCategoryFolder(
                        mediaId = BROWSE_ROOT_LIBRARY,
                        title = "Bibliothek",
                        subtitle = "${allTracks.size} Titel • $favCount Favoriten",
                        mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED,
                        iconRes = R.drawable.ic_auto_library,
                        browsableStyle = MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_CATEGORY_LIST_ITEM,
                        playableStyle = MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM
                    ),
                    createCategoryFolder(
                        mediaId = BROWSE_ROOT_ALBUMS,
                        title = "Alben",
                        subtitle = "$albumCount Alben",
                        mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_ALBUMS,
                        iconRes = R.drawable.ic_auto_album,
                        browsableStyle = MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_GRID_ITEM,
                        playableStyle = MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM
                    ),
                    createCategoryFolder(
                        mediaId = BROWSE_ROOT_ARTISTS,
                        title = "Künstler",
                        subtitle = "$artistCount Künstler",
                        mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_ARTISTS,
                        iconRes = R.drawable.ic_auto_artist,
                        browsableStyle = MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM,
                        playableStyle = MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM
                    ),
                    createCategoryFolder(
                        mediaId = BROWSE_ROOT_RADIO,
                        title = "Radio",
                        subtitle = if (radioCount > 0) "$radioCount Lieblingssender" else "Online-Radio entdecken",
                        mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_RADIO_STATIONS,
                        iconRes = R.drawable.ic_auto_radio,
                        browsableStyle = MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM,
                        playableStyle = MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM
                    )
                )

                val limit = params?.extras?.getInt(MediaConstants.EXTRAS_KEY_ROOT_CHILDREN_LIMIT, 4) ?: 4
                rootTabs.take(limit.coerceAtLeast(1))
            }

            parentId == BROWSE_ROOT_LIBRARY -> {
                val allTracks = trackDao.getAllTracksSync()
                val favCount = allTracks.count { it.isFavorite }
                val hiResCount = allTracks.count { it.isHiRes() }
                val mostPlayedCount = allTracks.count { it.playCount > 0 }
                val genreCount = allTracks.asSequence().map { it.genre }.filter { it.isNotBlank() }.distinct().count()

                listOf(
                    createCategoryFolder(
                        mediaId = BROWSE_ROOT_FAVORITES,
                        title = "Favoriten",
                        subtitle = "$favCount Lieblingstitel",
                        mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS,
                        iconRes = R.drawable.ic_auto_favorite
                    ),
                    createCategoryFolder(
                        mediaId = BROWSE_ROOT_HIRES,
                        title = "Hi-Res Audio",
                        subtitle = "$hiResCount Lossless & Hi-Res Titel",
                        mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED,
                        iconRes = R.drawable.ic_auto_hires
                    ),
                    createCategoryFolder(
                        mediaId = BROWSE_ROOT_MOST_PLAYED,
                        title = "Meistgespielt",
                        subtitle = if (mostPlayedCount > 0) "Top $mostPlayedCount Titel" else "Noch keine Wiedergaben",
                        mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS,
                        iconRes = R.drawable.ic_auto_most_played
                    ),
                    createCategoryFolder(
                        mediaId = BROWSE_ROOT_TRACKS,
                        title = "Alle Titel",
                        subtitle = "${allTracks.size} Titel A–Z",
                        mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED,
                        iconRes = R.drawable.ic_auto_tracks
                    ),
                    createCategoryFolder(
                        mediaId = BROWSE_ROOT_GENRES,
                        title = "Genres",
                        subtitle = "$genreCount Musikrichtungen",
                        mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_GENRES,
                        iconRes = R.drawable.ic_auto_genre
                    )
                )
            }

            parentId == BROWSE_ROOT_TRACKS -> {
                trackDao.getAllTracksSync().map { track ->
                    track.toBrowsableChildMediaItem(BrowseContext.ALL)
                }
            }

            parentId == BROWSE_ROOT_ALBUMS -> {
                val tracks = trackDao.getAllTracksSync()
                tracks.groupBy { it.albumId }.map { (albumId, albumTracks) ->
                    val first = albumTracks.first()
                    val hasHiRes = albumTracks.any { it.isHiRes() }
                    val subtitle = buildString {
                        append(first.artist)
                        append(" • ")
                        append("${albumTracks.size} Titel")
                        if (hasHiRes) append(" • Hi-Res")
                    }
                    MediaItem.Builder()
                        .setMediaId("$BROWSE_ALBUM_PREFIX$albumId")
                        .setMediaMetadata(
                            MediaMetadata.Builder()
                                .setTitle(first.album)
                                .setArtist(first.artist)
                                .setSubtitle(subtitle)
                                .setIsBrowsable(true)
                                .setIsPlayable(false)
                                .setMediaType(MediaMetadata.MEDIA_TYPE_ALBUM)
                                .setArtworkUri(SynapseArtworkProvider.toCarArtworkUri(this, first.albumArtUriString?.toUri()))
                                .setExtras(buildFolderStyleExtras(playableStyle = MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM))
                                .build()
                        )
                        .build()
                }.sortedBy { it.mediaMetadata.title.toString().lowercase() }
            }

            parentId.startsWith(BROWSE_ALBUM_PREFIX) -> {
                val albumId = parentId.removePrefix(BROWSE_ALBUM_PREFIX).toLongOrNull() ?: return emptyList()
                trackDao.getTracksForAlbumSync(albumId).map { track ->
                    track.toBrowsableChildMediaItem(BrowseContext.ALBUM, albumId.toString())
                }
            }

            parentId == BROWSE_ROOT_ARTISTS -> {
                val tracks = trackDao.getAllTracksSync()
                tracks.groupBy { it.artist }.map { (artistName, artistTracks) ->
                    val albumCount = artistTracks.map { it.albumId }.distinct().size
                    val artUri = artistTracks.firstNotNullOfOrNull { it.albumArtUriString?.toUri() }
                    val carArt = SynapseArtworkProvider.toCarArtworkUri(this, artUri)
                        ?: SynapseArtworkProvider.resourceUri(this, R.drawable.ic_auto_artist)
                    MediaItem.Builder()
                        .setMediaId("$BROWSE_ARTIST_PREFIX$artistName")
                        .setMediaMetadata(
                            MediaMetadata.Builder()
                                .setTitle(artistName)
                                .setSubtitle("$albumCount Alben • ${artistTracks.size} Titel")
                                .setIsBrowsable(true)
                                .setIsPlayable(false)
                                .setMediaType(MediaMetadata.MEDIA_TYPE_ARTIST)
                                .setArtworkUri(carArt)
                                .build()
                        )
                        .build()
                }.sortedBy { it.mediaMetadata.title.toString().lowercase() }
            }

            parentId.startsWith(BROWSE_ARTIST_PREFIX) -> {
                val artistName = parentId.removePrefix(BROWSE_ARTIST_PREFIX)
                val artistTracks = trackDao.getTracksForArtistSync(artistName)
                val albumGroups = artistTracks.groupBy { it.albumId }
                if (albumGroups.size > 1) {
                    val items = mutableListOf<MediaItem>()
                    albumGroups.entries
                        .sortedBy { it.value.first().album.lowercase() }
                        .forEach { (albumId, albumTracks) ->
                            val first = albumTracks.first()
                            items.add(
                                MediaItem.Builder()
                                    .setMediaId("$BROWSE_ALBUM_PREFIX$albumId")
                                    .setMediaMetadata(
                                        MediaMetadata.Builder()
                                            .setTitle(first.album)
                                            .setSubtitle("${albumTracks.size} Titel")
                                            .setIsBrowsable(true)
                                            .setIsPlayable(false)
                                            .setMediaType(MediaMetadata.MEDIA_TYPE_ALBUM)
                                            .setArtworkUri(SynapseArtworkProvider.toCarArtworkUri(this, first.albumArtUriString?.toUri()))
                                            .setExtras(
                                                Bundle().apply {
                                                    putString(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_GROUP_TITLE, "Alben")
                                                }
                                            )
                                            .build()
                                    )
                                    .build()
                            )
                        }
                    artistTracks.forEach { track ->
                        items.add(
                            track.toBrowsableChildMediaItem(
                                browseContext = BrowseContext.ARTIST,
                                contextArg = artistName,
                                groupTitle = "Alle Titel"
                            )
                        )
                    }
                    items
                } else {
                    artistTracks.map { track ->
                        track.toBrowsableChildMediaItem(BrowseContext.ARTIST, artistName)
                    }
                }
            }

            parentId == BROWSE_ROOT_FAVORITES -> {
                trackDao.getFavoriteTracksSync().map { track ->
                    track.toBrowsableChildMediaItem(BrowseContext.FAVORITES)
                }
            }

            parentId == BROWSE_ROOT_HIRES -> {
                trackDao.getHiResTracksSync().map { track ->
                    track.toBrowsableChildMediaItem(BrowseContext.HI_RES)
                }
            }

            parentId == BROWSE_ROOT_MOST_PLAYED -> {
                trackDao.getMostPlayedTracksSync().map { track ->
                    track.toBrowsableChildMediaItem(BrowseContext.MOST_PLAYED)
                }
            }

            parentId == BROWSE_ROOT_RADIO -> {
                val favorites = radioStationDao.getAllFavoritesSync()
                if (favorites.isNotEmpty()) {
                    favorites.map { it.toPlayableMediaItem() }
                } else if (params?.isOffline != true) {
                    try {
                        val topStations = radioApi.getTopVotedStations(limit = 20)
                        topStations.map { station ->
                            val entity = RadioStationEntity.fromDomainModel(station)
                            transientRadioStations[entity.stationuuid] = entity
                            entity.toPlayableMediaItem(groupTitle = "Top-Radiosender")
                        }
                    } catch (_: Exception) {
                        emptyList()
                    }
                } else {
                    emptyList()
                }
            }

            parentId == BROWSE_ROOT_GENRES -> {
                trackDao.getAllGenresSync().map { genreName ->
                    val count = trackDao.getTracksForGenreSync(genreName).size
                    MediaItem.Builder()
                        .setMediaId("$BROWSE_GENRE_PREFIX$genreName")
                        .setMediaMetadata(
                            MediaMetadata.Builder()
                                .setTitle(genreName)
                                .setSubtitle("$count Titel")
                                .setIsBrowsable(true)
                                .setIsPlayable(false)
                                .setMediaType(MediaMetadata.MEDIA_TYPE_GENRE)
                                .setArtworkUri(SynapseArtworkProvider.resourceUri(this, R.drawable.ic_auto_genre))
                                .build()
                        )
                        .build()
                }
            }

            parentId.startsWith(BROWSE_GENRE_PREFIX) -> {
                val genreName = parentId.removePrefix(BROWSE_GENRE_PREFIX)
                trackDao.getTracksForGenreSync(genreName).map { track ->
                    track.toBrowsableChildMediaItem(BrowseContext.GENRE, genreName)
                }
            }

            else -> emptyList()
        }
    }

    private fun getSingleMediaItem(mediaId: String): MediaItem? {
        when (mediaId) {
            BROWSE_ROOT_ID -> return createRootMediaItem()
            BROWSE_ROOT_LIBRARY -> return createCategoryFolder(
                BROWSE_ROOT_LIBRARY, "Bibliothek", "Musiksammlung", MediaMetadata.MEDIA_TYPE_FOLDER_MIXED, R.drawable.ic_auto_library
            )
            BROWSE_ROOT_TRACKS -> return createCategoryFolder(
                BROWSE_ROOT_TRACKS, "Alle Titel", "Sammlung durchsuchen", MediaMetadata.MEDIA_TYPE_FOLDER_MIXED, R.drawable.ic_auto_tracks
            )
            BROWSE_ROOT_ALBUMS -> return createCategoryFolder(
                BROWSE_ROOT_ALBUMS, "Alben", "Nach Alben sortiert", MediaMetadata.MEDIA_TYPE_FOLDER_ALBUMS, R.drawable.ic_auto_album
            )
            BROWSE_ROOT_ARTISTS -> return createCategoryFolder(
                BROWSE_ROOT_ARTISTS, "Künstler", "Nach Interpret sortiert", MediaMetadata.MEDIA_TYPE_FOLDER_ARTISTS, R.drawable.ic_auto_artist
            )
            BROWSE_ROOT_FAVORITES -> return createCategoryFolder(
                BROWSE_ROOT_FAVORITES, "Favoriten", "Lieblingstitel", MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS, R.drawable.ic_auto_favorite
            )
            BROWSE_ROOT_RADIO -> return createCategoryFolder(
                BROWSE_ROOT_RADIO, "Radio", "Online Radio", MediaMetadata.MEDIA_TYPE_FOLDER_RADIO_STATIONS, R.drawable.ic_auto_radio
            )
            BROWSE_ROOT_HIRES -> return createCategoryFolder(
                BROWSE_ROOT_HIRES, "Hi-Res Audio", "Lossless & High-Res", MediaMetadata.MEDIA_TYPE_FOLDER_MIXED, R.drawable.ic_auto_hires
            )
            BROWSE_ROOT_MOST_PLAYED -> return createCategoryFolder(
                BROWSE_ROOT_MOST_PLAYED, "Meistgespielt", "Top-Titel", MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS, R.drawable.ic_auto_most_played
            )
            BROWSE_ROOT_GENRES -> return createCategoryFolder(
                BROWSE_ROOT_GENRES, "Genres", "Nach Musikrichtung", MediaMetadata.MEDIA_TYPE_FOLDER_GENRES, R.drawable.ic_auto_genre
            )
        }

        if (mediaId.startsWith(BROWSE_ALBUM_PREFIX)) {
            val albumId = mediaId.removePrefix(BROWSE_ALBUM_PREFIX).toLongOrNull()
            val first = albumId?.let { trackDao.getTracksForAlbumSync(it).firstOrNull() }
            if (first != null) {
                return MediaItem.Builder()
                    .setMediaId(mediaId)
                    .setMediaMetadata(
                        MediaMetadata.Builder()
                            .setTitle(first.album)
                            .setArtist(first.artist)
                            .setIsBrowsable(true)
                            .setIsPlayable(false)
                            .setMediaType(MediaMetadata.MEDIA_TYPE_ALBUM)
                            .setArtworkUri(SynapseArtworkProvider.toCarArtworkUri(this, first.albumArtUriString?.toUri()))
                            .build()
                    )
                    .build()
            }
        }

        if (mediaId.startsWith(BROWSE_ARTIST_PREFIX)) {
            val artistName = mediaId.removePrefix(BROWSE_ARTIST_PREFIX)
            return MediaItem.Builder()
                .setMediaId(mediaId)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(artistName)
                        .setIsBrowsable(true)
                        .setIsPlayable(false)
                        .setMediaType(MediaMetadata.MEDIA_TYPE_ARTIST)
                        .setArtworkUri(SynapseArtworkProvider.resourceUri(this, R.drawable.ic_auto_artist))
                        .build()
                )
                .build()
        }

        if (mediaId.startsWith(BROWSE_GENRE_PREFIX)) {
            val genreName = mediaId.removePrefix(BROWSE_GENRE_PREFIX)
            return MediaItem.Builder()
                .setMediaId(mediaId)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(genreName)
                        .setIsBrowsable(true)
                        .setIsPlayable(false)
                        .setMediaType(MediaMetadata.MEDIA_TYPE_GENRE)
                        .setArtworkUri(SynapseArtworkProvider.resourceUri(this, R.drawable.ic_auto_genre))
                        .build()
                )
                .build()
        }

        if (mediaId.startsWith(BROWSE_RADIO_PREFIX)) {
            val uuid = mediaId.removePrefix(BROWSE_RADIO_PREFIX)
            val station = radioStationDao.getFavoriteByUuidSync(uuid) ?: transientRadioStations[uuid]
            if (station != null) return station.toPlayableMediaItem()
        }

        val trackId = AndroidAutoMediaHelper.extractTrackId(mediaId)
        if (trackId != null) {
            val track = trackDao.getTrackByIdSync(trackId)
            if (track != null) return track.toPlayableMediaItem()
        }

        return null
    }

    private data class ResolvedQueue(
        val items: List<MediaItem>,
        val startIndex: Int = 0
    )

    private suspend fun resolvePlayableMediaItems(requestItem: MediaItem): ResolvedQueue {
        val searchQuery = requestItem.requestMetadata.searchQuery
        if (!searchQuery.isNullOrBlank()) {
            return resolveVoiceSearchQueue(searchQuery)
        }

        val mediaId = requestItem.mediaId

        // 1. Kontext-kodierter Track (z. B. aus Album, Künstler, Favoriten, Suche ...)
        val parsedCtx = AndroidAutoMediaHelper.parseContextTrackId(mediaId)
        if (parsedCtx != null) {
            val contextTracks = when (parsedCtx.context) {
                BrowseContext.ALL -> trackDao.getAllTracksSync()
                BrowseContext.FAVORITES -> trackDao.getFavoriteTracksSync()
                BrowseContext.HI_RES -> trackDao.getHiResTracksSync()
                BrowseContext.MOST_PLAYED -> trackDao.getMostPlayedTracksSync()
                BrowseContext.ALBUM -> parsedCtx.contextArg?.toLongOrNull()
                    ?.let { trackDao.getTracksForAlbumSync(it) }.orEmpty()
                BrowseContext.ARTIST -> parsedCtx.contextArg
                    ?.let { trackDao.getTracksForArtistSync(it) }.orEmpty()
                BrowseContext.GENRE -> parsedCtx.contextArg
                    ?.let { trackDao.getTracksForGenreSync(it) }.orEmpty()
                BrowseContext.SEARCH -> parsedCtx.contextArg
                    ?.let { trackDao.searchTracksSync(it) }.orEmpty()
            }
            if (contextTracks.isNotEmpty()) {
                val idx = contextTracks.indexOfFirst { it.id == parsedCtx.trackId }.coerceAtLeast(0)
                return ResolvedQueue(contextTracks.map { it.toPlayableMediaItem() }, idx)
            }
        }

        // 2. Radiosender (inkl. gesamter Radio-Favoriten-Queue für Next/Prev im Auto)
        if (mediaId.startsWith(BROWSE_RADIO_PREFIX)) {
            val uuid = mediaId.removePrefix(BROWSE_RADIO_PREFIX)
            val favorites = radioStationDao.getAllFavoritesSync()
            val favIndex = favorites.indexOfFirst { it.stationuuid == uuid }
            if (favIndex >= 0) {
                val selected = favorites[favIndex]
                val resolvedUrl = radioApi.resolvePlaylistUrlIfNeeded(selected.url)
                val queue = favorites.mapIndexed { idx, station ->
                    if (idx == favIndex) station.copy(url = resolvedUrl).toPlayableMediaItem()
                    else station.toPlayableMediaItem()
                }
                return ResolvedQueue(queue, favIndex)
            }
            val transient = transientRadioStations[uuid]
            if (transient != null) {
                val resolvedUrl = radioApi.resolvePlaylistUrlIfNeeded(transient.url)
                return ResolvedQueue(listOf(transient.copy(url = resolvedUrl).toPlayableMediaItem()), 0)
            }
        }

        // 3. Direkte Track-ID
        val trackId = mediaId.toLongOrNull()
        if (trackId != null) {
            val track = trackDao.getTrackByIdSync(trackId)
            if (track != null) {
                return ResolvedQueue(listOf(track.toPlayableMediaItem()), 0)
            }
        }

        // 4. Ordner direkt abspielen (z. B. "Album abspielen" / "Favoriten abspielen")
        when {
            mediaId.startsWith(BROWSE_ALBUM_PREFIX) -> {
                val albumId = mediaId.removePrefix(BROWSE_ALBUM_PREFIX).toLongOrNull()
                if (albumId != null) {
                    val items = trackDao.getTracksForAlbumSync(albumId).map { it.toPlayableMediaItem() }
                    return ResolvedQueue(items, 0)
                }
            }
            mediaId.startsWith(BROWSE_ARTIST_PREFIX) -> {
                val artistName = mediaId.removePrefix(BROWSE_ARTIST_PREFIX)
                return ResolvedQueue(trackDao.getTracksForArtistSync(artistName).map { it.toPlayableMediaItem() }, 0)
            }
            mediaId.startsWith(BROWSE_GENRE_PREFIX) -> {
                val genreName = mediaId.removePrefix(BROWSE_GENRE_PREFIX)
                return ResolvedQueue(trackDao.getTracksForGenreSync(genreName).map { it.toPlayableMediaItem() }, 0)
            }
            mediaId == BROWSE_ROOT_TRACKS || mediaId == BROWSE_ROOT_LIBRARY -> {
                return ResolvedQueue(trackDao.getAllTracksSync().map { it.toPlayableMediaItem() }, 0)
            }
            mediaId == BROWSE_ROOT_FAVORITES -> {
                return ResolvedQueue(trackDao.getFavoriteTracksSync().map { it.toPlayableMediaItem() }, 0)
            }
            mediaId == BROWSE_ROOT_HIRES -> {
                return ResolvedQueue(trackDao.getHiResTracksSync().map { it.toPlayableMediaItem() }, 0)
            }
            mediaId == BROWSE_ROOT_MOST_PLAYED -> {
                return ResolvedQueue(trackDao.getMostPlayedTracksSync().map { it.toPlayableMediaItem() }, 0)
            }
            mediaId == BROWSE_ROOT_RADIO -> {
                val favs = radioStationDao.getAllFavoritesSync()
                if (favs.isNotEmpty()) {
                    val firstResolvedUrl = radioApi.resolvePlaylistUrlIfNeeded(favs.first().url)
                    val queue = favs.mapIndexed { idx, station ->
                        if (idx == 0) station.copy(url = firstResolvedUrl).toPlayableMediaItem()
                        else station.toPlayableMediaItem()
                    }
                    return ResolvedQueue(queue, 0)
                }
            }
            mediaId.isBlank() && requestItem.requestMetadata.mediaUri == null && requestItem.localConfiguration?.uri == null -> {
                // Generisches "Spiele Musik" ohne Suchbegriff
                val fallback = trackDao.getFavoriteTracksSync().ifEmpty { trackDao.getAllTracksSync() }
                return ResolvedQueue(fallback.map { it.toPlayableMediaItem() }, 0)
            }
        }

        // 5. Fallback: MediaItem hat bereits eine URI
        val fallbackUri = requestItem.localConfiguration?.uri ?: requestItem.requestMetadata.mediaUri
        return if (fallbackUri != null) {
            val built = if (requestItem.localConfiguration?.uri != null) {
                requestItem
            } else {
                requestItem.buildUpon().setUri(fallbackUri).build()
            }
            ResolvedQueue(listOf(built), 0)
        } else {
            ResolvedQueue(emptyList(), 0)
        }
    }

    private suspend fun resolveVoiceSearchQueue(query: String): ResolvedQueue {
        val cleanQuery = query.trim()
        val matchingTracks = trackDao.searchTracksSync(cleanQuery)
        if (matchingTracks.isNotEmpty()) {
            return ResolvedQueue(matchingTracks.map { it.toPlayableMediaItem() }, 0)
        }

        val matchingStations = radioStationDao.getAllFavoritesSync().filter {
            it.name.contains(cleanQuery, ignoreCase = true) ||
                it.tags.contains(cleanQuery, ignoreCase = true)
        }
        if (matchingStations.isNotEmpty()) {
            val firstUrl = radioApi.resolvePlaylistUrlIfNeeded(matchingStations.first().url)
            val queue = matchingStations.mapIndexed { idx, station ->
                if (idx == 0) station.copy(url = firstUrl).toPlayableMediaItem()
                else station.toPlayableMediaItem()
            }
            return ResolvedQueue(queue, 0)
        }

        // Fallback bei unbekannter Sprachanfrage: Favoriten oder Bibliothek abspielen
        val fallback = trackDao.getFavoriteTracksSync().ifEmpty { trackDao.getAllTracksSync() }
        return ResolvedQueue(fallback.map { it.toPlayableMediaItem() }, 0)
    }

    private fun searchLibraryItems(query: String): List<MediaItem> {
        val cleanQuery = query.trim()
        val results = mutableListOf<MediaItem>()

        val tracks = trackDao.searchTracksSync(cleanQuery)
        tracks.forEach { track ->
            results.add(
                track.toBrowsableChildMediaItem(
                    browseContext = BrowseContext.SEARCH,
                    contextArg = cleanQuery,
                    groupTitle = "Titel"
                )
            )
        }

        val radioMatches = radioStationDao.getAllFavoritesSync().filter {
            it.name.contains(cleanQuery, ignoreCase = true) ||
                it.tags.contains(cleanQuery, ignoreCase = true) ||
                it.country.contains(cleanQuery, ignoreCase = true)
        }
        radioMatches.forEach { station ->
            results.add(station.toPlayableMediaItem(groupTitle = "Online Radio"))
        }

        return results
    }

    private suspend fun resolveSavedItem(savedId: String): MediaItem? {
        if (savedId.startsWith(BROWSE_RADIO_PREFIX)) {
            val uuid = savedId.removePrefix(BROWSE_RADIO_PREFIX)
            val station = radioStationDao.getFavoriteByUuidSync(uuid) ?: transientRadioStations[uuid]
            if (station != null) {
                val resolvedUrl = try {
                    radioApi.resolvePlaylistUrlIfNeeded(station.url)
                } catch (_: Exception) {
                    station.url
                }
                return station.copy(url = resolvedUrl).toPlayableMediaItem()
            }
            return null
        }
        val trackId = savedId.toLongOrNull() ?: return null
        return trackDao.getTrackByIdSync(trackId)?.toPlayableMediaItem()
    }

    private fun createCategoryFolder(
        mediaId: String,
        title: String,
        subtitle: String,
        mediaType: Int,
        @DrawableRes iconRes: Int,
        browsableStyle: Int = MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM,
        playableStyle: Int = MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM
    ): MediaItem {
        return MediaItem.Builder()
            .setMediaId(mediaId)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setSubtitle(subtitle)
                    .setIsBrowsable(true)
                    .setIsPlayable(false)
                    .setMediaType(mediaType)
                    .setArtworkUri(SynapseArtworkProvider.resourceUri(this, iconRes))
                    .setExtras(buildFolderStyleExtras(browsableStyle, playableStyle))
                    .build()
            )
            .build()
    }

    private fun buildFolderStyleExtras(
        browsableStyle: Int = MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM,
        playableStyle: Int = MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM
    ): Bundle {
        return Bundle().apply {
            putInt(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_BROWSABLE, browsableStyle)
            putInt(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_PLAYABLE, playableStyle)
        }
    }

    private fun TrackEntity.toBrowsableChildMediaItem(
        browseContext: BrowseContext,
        contextArg: String? = null,
        groupTitle: String? = null
    ): MediaItem {
        val contextId = AndroidAutoMediaHelper.encodeContextTrackId(browseContext, id, contextArg)
        return toMediaItemWithId(contextId, groupTitle)
    }

    private fun TrackEntity.toPlayableMediaItem(): MediaItem {
        return toMediaItemWithId(id.toString(), groupTitle = null)
    }

    private fun TrackEntity.toMediaItemWithId(mediaId: String, groupTitle: String?): MediaItem {
        val extras = Bundle().apply {
            putLong(
                MediaConstants.EXTRAS_KEY_DOWNLOAD_STATUS,
                MediaConstants.EXTRAS_VALUE_STATUS_DOWNLOADED
            )
            if (!groupTitle.isNullOrBlank()) {
                putString(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_GROUP_TITLE, groupTitle)
            }
        }
        val subtitle = buildString {
            append(artist)
            val qualityTag = formatQualityBadge()
            if (qualityTag.isNotEmpty()) {
                append(" • ").append(qualityTag)
            }
        }
        return MediaItem.Builder()
            .setMediaId(mediaId)
            .setUri(Uri.parse(contentUriString))
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setArtist(artist)
                    .setAlbumTitle(album)
                    .setSubtitle(subtitle)
                    .setGenre(genre)
                    .setTrackNumber(trackNumber)
                    .setDurationMs(durationMs.takeIf { it > 0L })
                    .setIsBrowsable(false)
                    .setIsPlayable(true)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
                    .setArtworkUri(SynapseArtworkProvider.toCarArtworkUri(this@PlaybackService, albumArtUriString?.toUri()))
                    .setExtras(extras)
                    .build()
            )
            .build()
    }

    private fun RadioStationEntity.toPlayableMediaItem(groupTitle: String? = null): MediaItem {
        val extras = Bundle().apply {
            if (!groupTitle.isNullOrBlank()) {
                putString(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_GROUP_TITLE, groupTitle)
            }
        }
        val subtitle = buildString {
            if (country.isNotBlank()) append(country) else append("Web Radio")
            if (codec.isNotBlank() && bitrate > 0) {
                append(" • ").append(codec).append(" ").append(bitrate).append(" kbps")
            }
        }
        val carArt = SynapseArtworkProvider.toCarArtworkUri(
            this@PlaybackService,
            favicon?.takeIf { it.isNotBlank() }?.toUri()
        ) ?: SynapseArtworkProvider.resourceUri(this@PlaybackService, R.drawable.ic_auto_radio)

        return MediaItem.Builder()
            .setMediaId("$BROWSE_RADIO_PREFIX$stationuuid")
            .setUri(url.toUri())
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(name)
                    .setArtist(subtitle)
                    .setAlbumTitle(tags.ifBlank { "Live Stream" })
                    .setSubtitle(subtitle)
                    .setGenre(tags.ifBlank { "Web Radio" })
                    .setIsBrowsable(false)
                    .setIsPlayable(true)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_RADIO_STATION)
                    .setArtworkUri(carArt)
                    .setExtras(extras)
                    .build()
            )
            .build()
    }

    private fun TrackEntity.isHiRes(): Boolean {
        return format.equals("DSD", ignoreCase = true) ||
            (isLossless && (sampleRate >= 48000 || bitDepth >= 24))
    }

    private fun TrackEntity.formatQualityBadge(): String {
        return when {
            format.equals("DSD", ignoreCase = true) -> "DSD"
            isHiRes() && bitDepth > 0 && sampleRate > 0 -> {
                val khz = if (sampleRate % 1000 == 0) (sampleRate / 1000).toString() else String.format(Locale.US, "%.1f", sampleRate / 1000.0)
                "Hi-Res ${bitDepth}bit/${khz}kHz"
            }
            isLossless -> format.uppercase()
            else -> ""
        }
    }

    private fun toggleCurrentItemFavorite() {
        val currentItem = audioEngine.player.currentMediaItem ?: return
        val mediaId = currentItem.mediaId
        serviceScope.launch(Dispatchers.IO) {
            if (mediaId.startsWith(BROWSE_RADIO_PREFIX)) {
                val uuid = mediaId.removePrefix(BROWSE_RADIO_PREFIX)
                val isFav = radioStationDao.isFavorite(uuid)
                if (isFav) {
                    radioStationDao.deleteFavorite(uuid)
                } else {
                    val entity = transientRadioStations[uuid] ?: RadioStationEntity(
                        stationuuid = uuid,
                        name = currentItem.mediaMetadata.title?.toString() ?: "Radio",
                        url = currentItem.localConfiguration?.uri?.toString().orEmpty(),
                        favicon = currentItem.mediaMetadata.artworkUri?.toString(),
                        tags = currentItem.mediaMetadata.genre?.toString().orEmpty(),
                        country = "",
                        codec = "STREAM",
                        bitrate = 128
                    )
                    if (entity.url.isNotBlank()) {
                        radioStationDao.insertFavorite(entity)
                    }
                }
                mediaLibrarySession?.notifyChildrenChanged(BROWSE_ROOT_RADIO, Int.MAX_VALUE, null)
            } else {
                val trackId = AndroidAutoMediaHelper.extractTrackId(mediaId) ?: return@launch
                val track = trackDao.getTrackByIdSync(trackId) ?: return@launch
                trackDao.setFavorite(trackId, !track.isFavorite)
                mediaLibrarySession?.notifyChildrenChanged(BROWSE_ROOT_FAVORITES, Int.MAX_VALUE, null)
            }
            withContext(Dispatchers.Main) {
                refreshCarMediaButtonPreferences()
            }
        }
    }

    private fun refreshCarMediaButtonPreferences() {
        val session = mediaLibrarySession ?: return
        val currentMediaId = audioEngine.player.currentMediaItem?.mediaId
        val shuffleEnabled = audioEngine.player.shuffleModeEnabled
        val repeatMode = audioEngine.player.repeatMode

        serviceScope.launch(Dispatchers.IO) {
            val isFavorite = when {
                currentMediaId == null -> false
                currentMediaId.startsWith(BROWSE_RADIO_PREFIX) -> {
                    radioStationDao.isFavorite(currentMediaId.removePrefix(BROWSE_RADIO_PREFIX))
                }
                else -> {
                    val trackId = AndroidAutoMediaHelper.extractTrackId(currentMediaId)
                    if (trackId != null) trackDao.getTrackByIdSync(trackId)?.isFavorite == true else false
                }
            }
            withContext(Dispatchers.Main) {
                val buttons = buildCarMediaButtonPreferences(
                    isCurrentFavorite = isFavorite,
                    shuffleEnabled = shuffleEnabled,
                    repeatMode = repeatMode
                )
                session.setMediaButtonPreferences(buttons)
            }
        }
    }

    private fun buildCarMediaButtonPreferences(
        isCurrentFavorite: Boolean,
        shuffleEnabled: Boolean = audioEngine.player.shuffleModeEnabled,
        repeatMode: Int = audioEngine.player.repeatMode
    ): List<CommandButton> {
        val favoriteButton = CommandButton.Builder(
            if (isCurrentFavorite) CommandButton.ICON_HEART_FILLED else CommandButton.ICON_HEART_UNFILLED
        )
            .setDisplayName(if (isCurrentFavorite) "Favorit entfernen" else "Als Favorit speichern")
            .setSessionCommand(SessionCommand(COMMAND_TOGGLE_FAVORITE, Bundle.EMPTY))
            .setSlots(CommandButton.SLOT_FORWARD_SECONDARY, CommandButton.SLOT_OVERFLOW)
            .build()

        val shuffleButton = CommandButton.Builder(
            if (shuffleEnabled) CommandButton.ICON_SHUFFLE_ON else CommandButton.ICON_SHUFFLE_OFF
        )
            .setDisplayName(if (shuffleEnabled) "Zufall: An" else "Zufall: Aus")
            .setSessionCommand(SessionCommand(COMMAND_TOGGLE_SHUFFLE, Bundle.EMPTY))
            .setSlots(CommandButton.SLOT_OVERFLOW)
            .build()

        val (repeatIcon, repeatLabel) = when (repeatMode) {
            Player.REPEAT_MODE_ALL -> CommandButton.ICON_REPEAT_ALL to "Wiederholen: Alle"
            Player.REPEAT_MODE_ONE -> CommandButton.ICON_REPEAT_ONE to "Wiederholen: Titel"
            else -> CommandButton.ICON_REPEAT_OFF to "Wiederholen: Aus"
        }
        val repeatButton = CommandButton.Builder(repeatIcon)
            .setDisplayName(repeatLabel)
            .setSessionCommand(SessionCommand(COMMAND_CYCLE_REPEAT, Bundle.EMPTY))
            .setSlots(CommandButton.SLOT_OVERFLOW)
            .build()

        return listOf(favoriteButton, shuffleButton, repeatButton)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TOGGLE_PLAY -> {
                if (audioEngine.player.isPlaying) {
                    audioEngine.player.pause()
                } else {
                    if (audioEngine.player.playbackState == Player.STATE_IDLE) {
                        audioEngine.player.prepare()
                    }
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
                if (!isPlaying) {
                    saveCurrentPlaybackState()
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                updateWidget()
                refreshCarMediaButtonPreferences()
                saveCurrentPlaybackState()

                val trackId = AndroidAutoMediaHelper.extractTrackId(mediaItem?.mediaId)
                if (trackId != null && trackId > 0L && trackId != lastCountedTrackId) {
                    lastCountedTrackId = trackId
                    serviceScope.launch(Dispatchers.IO) {
                        trackDao.incrementPlayCount(trackId)
                    }
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                updateWidget()
            }

            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                refreshCarMediaButtonPreferences()
                saveCurrentPlaybackState()
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                refreshCarMediaButtonPreferences()
                saveCurrentPlaybackState()
            }
        })
    }

    private fun saveCurrentPlaybackState() {
        val player = audioEngine.player
        val count = player.mediaItemCount
        if (count == 0) return

        val queueIds = (0 until count).map { idx ->
            player.getMediaItemAt(idx).mediaId
        }.filter { it.isNotBlank() }
        if (queueIds.isEmpty()) return

        val currentIndex = player.currentMediaItemIndex.coerceIn(0, queueIds.lastIndex)
        val currentPos = player.currentPosition.coerceAtLeast(0L)
        val shuffle = player.shuffleModeEnabled
        val repeat = player.repeatMode

        serviceScope.launch(Dispatchers.IO) {
            playbackStatePrefs.saveState(
                queueMediaIds = queueIds,
                currentIndex = currentIndex,
                positionMs = currentPos,
                shuffleEnabled = shuffle,
                repeatMode = repeat
            )
        }
    }

    private fun updateWidget() {
        val currentItem = audioEngine.player.currentMediaItem
        val metadata = currentItem?.mediaMetadata
        val title = metadata?.title?.toString() ?: "Keine Wiedergabe"
        val artist = metadata?.artist?.toString() ?: "Synapse Music • CHFDev (Christian Franke)"
        val artUri = metadata?.artworkUri?.toString()
        val isPlaying = audioEngine.player.isPlaying
        val mediaId = currentItem?.mediaId

        serviceScope.launch(Dispatchers.IO) {
            val trackId = AndroidAutoMediaHelper.extractTrackId(mediaId)
            val isHiRes = if (trackId != null && trackId > 0L) {
                val track = trackDao.getTrackByIdSync(trackId)
                track != null && track.isHiRes()
            } else {
                false
            }
            SynapseWidgetProvider.notifyStateChanged(
                context = this@PlaybackService,
                title = title,
                artist = artist,
                isPlaying = isPlaying,
                isHiRes = isHiRes,
                artUriString = artUri
            )
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? {
        return mediaLibrarySession
    }

    override fun onDestroy() {
        saveCurrentPlaybackState()
        mediaLibrarySession?.run {
            release()
            mediaLibrarySession = null
        }
        serviceScope.cancel()
        audioOutputManager.stopListening()
        audioEngine.release()
        super.onDestroy()
    }

    companion object {
        private const val ANDROID_AUTO_PACKAGE = "com.google.android.projection.gearhead"

        const val ACTION_TOGGLE_PLAY = "com.synapsemusic.dev2.action.TOGGLE_PLAY"
        const val ACTION_NEXT = "com.synapsemusic.dev2.action.NEXT"
        const val ACTION_PREV = "com.synapsemusic.dev2.action.PREV"

        const val COMMAND_APPLY_PARAMETRIC_EQ = "com.synapsemusic.dev2.cmd.APPLY_PARAMETRIC_EQ"
        const val COMMAND_RELOAD_EQ = "com.synapsemusic.dev2.cmd.RELOAD_EQ"
        const val COMMAND_SET_AUDIO_OFFLOAD = "com.synapsemusic.dev2.cmd.SET_AUDIO_OFFLOAD"

        const val COMMAND_TOGGLE_FAVORITE = "com.synapsemusic.dev2.cmd.TOGGLE_FAVORITE"
        const val COMMAND_TOGGLE_SHUFFLE = "com.synapsemusic.dev2.cmd.TOGGLE_SHUFFLE"
        const val COMMAND_CYCLE_REPEAT = "com.synapsemusic.dev2.cmd.CYCLE_REPEAT"

        const val BROWSE_ROOT_ID = "root"
        const val BROWSE_ROOT_LIBRARY = "root/library"
        const val BROWSE_ROOT_TRACKS = "root/tracks"
        const val BROWSE_ROOT_ALBUMS = "root/albums"
        const val BROWSE_ROOT_ARTISTS = "root/artists"
        const val BROWSE_ROOT_FAVORITES = "root/favorites"
        const val BROWSE_ROOT_RADIO = "root/radio"
        const val BROWSE_ROOT_HIRES = "root/hires"
        const val BROWSE_ROOT_MOST_PLAYED = "root/most_played"
        const val BROWSE_ROOT_GENRES = "root/genres"
        const val BROWSE_ALBUM_PREFIX = "album/"
        const val BROWSE_ARTIST_PREFIX = "artist/"
        const val BROWSE_GENRE_PREFIX = "genre/"
        const val BROWSE_RADIO_PREFIX = "radio/"
    }
}
