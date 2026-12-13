package com.synapsemusic.dev2.player

import androidx.media3.common.MediaItem
import com.synapsemusic.dev2.data.db.RadioStationDao
import com.synapsemusic.dev2.data.db.TrackDao
import com.synapsemusic.dev2.data.db.RadioStationEntity
import com.synapsemusic.dev2.data.network.RadioBrowserApi
import java.util.concurrent.ConcurrentHashMap

/**
 * Löst MediaItems (Tracks, Alben, Radiosender, Suchanfragen) in abspielbare
 * Queues auf. Aus PlaybackService ausgelagert.
 */
class QueueResolver(
    private val trackDao: TrackDao,
    private val radioStationDao: RadioStationDao,
    private val radioApi: RadioBrowserApi,
    private val transientRadioStations: ConcurrentHashMap<String, RadioStationEntity>,
    private val mediaItemFactory: MediaItemFactory
) {
    data class ResolvedQueue(
        val items: List<MediaItem>,
        val startIndex: Int = 0
    )

    suspend fun resolvePlayableMediaItems(requestItem: MediaItem): ResolvedQueue {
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
                return ResolvedQueue(contextTracks.map { mediaItemFactory.trackToPlayableMediaItem(it) }, idx)
            }
        }

        // 2. Radiosender (inkl. gesamter Radio-Favoriten-Queue für Next/Prev im Auto)
        if (mediaId.startsWith(PlaybackService.BROWSE_RADIO_PREFIX)) {
            val uuid = mediaId.removePrefix(PlaybackService.BROWSE_RADIO_PREFIX)
            val favorites = radioStationDao.getAllFavoritesSync()
            val favIndex = favorites.indexOfFirst { it.stationuuid == uuid }
            if (favIndex >= 0) {
                val selected = favorites[favIndex]
                val resolvedUrl = radioApi.resolvePlaylistUrlIfNeeded(selected.url)
                val queue = favorites.mapIndexed { idx, station ->
                    if (idx == favIndex) mediaItemFactory.radioToPlayableMediaItem(station.copy(url = resolvedUrl))
                    else mediaItemFactory.radioToPlayableMediaItem(station)
                }
                return ResolvedQueue(queue, favIndex)
            }
            val transient = transientRadioStations[uuid]
            if (transient != null) {
                val resolvedUrl = radioApi.resolvePlaylistUrlIfNeeded(transient.url)
                return ResolvedQueue(listOf(mediaItemFactory.radioToPlayableMediaItem(transient.copy(url = resolvedUrl))), 0)
            }
        }

        // 3. Direkte Track-ID
        val trackId = mediaId.toLongOrNull()
        if (trackId != null) {
            val track = trackDao.getTrackByIdSync(trackId)
            if (track != null) {
                return ResolvedQueue(listOf(mediaItemFactory.trackToPlayableMediaItem(track)), 0)
            }
        }

        // 4. Ordner direkt abspielen (z. B. "Album abspielen" / "Favoriten abspielen")
        when {
            mediaId.startsWith(PlaybackService.BROWSE_ALBUM_PREFIX) -> {
                val albumId = mediaId.removePrefix(PlaybackService.BROWSE_ALBUM_PREFIX).toLongOrNull()
                if (albumId != null) {
                    val items = trackDao.getTracksForAlbumSync(albumId).map { mediaItemFactory.trackToPlayableMediaItem(it) }
                    return ResolvedQueue(items, 0)
                }
            }
            mediaId.startsWith(PlaybackService.BROWSE_ARTIST_PREFIX) -> {
                val artistName = mediaId.removePrefix(PlaybackService.BROWSE_ARTIST_PREFIX)
                return ResolvedQueue(trackDao.getTracksForArtistSync(artistName).map { mediaItemFactory.trackToPlayableMediaItem(it) }, 0)
            }
            mediaId.startsWith(PlaybackService.BROWSE_GENRE_PREFIX) -> {
                val genreName = mediaId.removePrefix(PlaybackService.BROWSE_GENRE_PREFIX)
                return ResolvedQueue(trackDao.getTracksForGenreSync(genreName).map { mediaItemFactory.trackToPlayableMediaItem(it) }, 0)
            }
            mediaId == PlaybackService.BROWSE_ROOT_TRACKS || mediaId == PlaybackService.BROWSE_ROOT_LIBRARY -> {
                return ResolvedQueue(trackDao.getAllTracksSync().map { mediaItemFactory.trackToPlayableMediaItem(it) }, 0)
            }
            mediaId == PlaybackService.BROWSE_ROOT_FAVORITES -> {
                return ResolvedQueue(trackDao.getFavoriteTracksSync().map { mediaItemFactory.trackToPlayableMediaItem(it) }, 0)
            }
            mediaId == PlaybackService.BROWSE_ROOT_HIRES -> {
                return ResolvedQueue(trackDao.getHiResTracksSync().map { mediaItemFactory.trackToPlayableMediaItem(it) }, 0)
            }
            mediaId == PlaybackService.BROWSE_ROOT_MOST_PLAYED -> {
                return ResolvedQueue(trackDao.getMostPlayedTracksSync().map { mediaItemFactory.trackToPlayableMediaItem(it) }, 0)
            }
            mediaId == PlaybackService.BROWSE_ROOT_RADIO -> {
                val favs = radioStationDao.getAllFavoritesSync()
                if (favs.isNotEmpty()) {
                    val firstResolvedUrl = radioApi.resolvePlaylistUrlIfNeeded(favs.first().url)
                    val queue = favs.mapIndexed { idx, station ->
                        if (idx == 0) mediaItemFactory.radioToPlayableMediaItem(station.copy(url = firstResolvedUrl))
                        else mediaItemFactory.radioToPlayableMediaItem(station)
                    }
                    return ResolvedQueue(queue, 0)
                }
            }
            mediaId.isBlank() && requestItem.requestMetadata.mediaUri == null && requestItem.localConfiguration?.uri == null -> {
                // Generisches "Spiele Musik" ohne Suchbegriff
                val fallback = trackDao.getFavoriteTracksSync().ifEmpty { trackDao.getAllTracksSync() }
                return ResolvedQueue(fallback.map { mediaItemFactory.trackToPlayableMediaItem(it) }, 0)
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

    suspend fun resolveVoiceSearchQueue(query: String): ResolvedQueue {
        val cleanQuery = query.trim()
        val matchingTracks = trackDao.searchTracksSync(cleanQuery)
        if (matchingTracks.isNotEmpty()) {
            return ResolvedQueue(matchingTracks.map { mediaItemFactory.trackToPlayableMediaItem(it) }, 0)
        }

        val matchingStations = radioStationDao.getAllFavoritesSync().filter {
            it.name.contains(cleanQuery, ignoreCase = true) ||
                it.tags.contains(cleanQuery, ignoreCase = true)
        }
        if (matchingStations.isNotEmpty()) {
            val firstUrl = radioApi.resolvePlaylistUrlIfNeeded(matchingStations.first().url)
            val queue = matchingStations.mapIndexed { idx, station ->
                if (idx == 0) mediaItemFactory.radioToPlayableMediaItem(station.copy(url = firstUrl))
                else mediaItemFactory.radioToPlayableMediaItem(station)
            }
            return ResolvedQueue(queue, 0)
        }

        // Fallback bei unbekannter Sprachanfrage: Favoriten oder Bibliothek abspielen
        val fallback = trackDao.getFavoriteTracksSync().ifEmpty { trackDao.getAllTracksSync() }
        return ResolvedQueue(fallback.map { mediaItemFactory.trackToPlayableMediaItem(it) }, 0)
    }

    fun searchLibraryItems(query: String): List<MediaItem> {
        val cleanQuery = query.trim()
        val results = mutableListOf<MediaItem>()

        val tracks = trackDao.searchTracksSync(cleanQuery)
        tracks.forEach { track ->
            results.add(
                mediaItemFactory.trackToBrowsableChildMediaItem(
                    track,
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
            results.add(mediaItemFactory.radioToPlayableMediaItem(station, groupTitle = "Online Radio"))
        }

        return results
    }

    suspend fun resolveSavedItem(savedId: String): MediaItem? {
        if (savedId.startsWith(PlaybackService.BROWSE_RADIO_PREFIX)) {
            val uuid = savedId.removePrefix(PlaybackService.BROWSE_RADIO_PREFIX)
            val station = radioStationDao.getFavoriteByUuidSync(uuid) ?: transientRadioStations[uuid]
            if (station != null) {
                val resolvedUrl = try {
                    radioApi.resolvePlaylistUrlIfNeeded(station.url)
                } catch (_: Exception) {
                    station.url
                }
                return mediaItemFactory.radioToPlayableMediaItem(station.copy(url = resolvedUrl))
            }
            return null
        }
        val trackId = savedId.toLongOrNull() ?: return null
        return trackDao.getTrackByIdSync(trackId)?.let { mediaItemFactory.trackToPlayableMediaItem(it) }
    }
}
