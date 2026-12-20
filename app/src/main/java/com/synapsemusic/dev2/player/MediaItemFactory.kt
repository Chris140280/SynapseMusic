package com.synapsemusic.dev2.player

import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.annotation.DrawableRes
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaConstants
import com.synapsemusic.dev2.R
import com.synapsemusic.dev2.data.db.RadioStationEntity
import com.synapsemusic.dev2.data.db.TrackEntity
import java.util.Locale

/**
 * Baut MediaItems für Browsing (Android Auto) und Wiedergabe.
 * Aus PlaybackService ausgelagert.
 */
@OptIn(UnstableApi::class)
class MediaItemFactory(private val context: Context) {

    fun createCategoryFolder(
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
                    .setArtworkUri(SynapseArtworkProvider.resourceUri(context, iconRes))
                    .setExtras(buildFolderStyleExtras(browsableStyle, playableStyle))
                    .build()
            )
            .build()
    }

    fun buildFolderStyleExtras(
        browsableStyle: Int = MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM,
        playableStyle: Int = MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM
    ): Bundle {
        return Bundle().apply {
            putInt(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_BROWSABLE, browsableStyle)
            putInt(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_PLAYABLE, playableStyle)
        }
    }

    fun trackToBrowsableChildMediaItem(
        track: TrackEntity,
        browseContext: BrowseContext,
        contextArg: String? = null,
        groupTitle: String? = null
    ): MediaItem {
        val contextId = AndroidAutoMediaHelper.encodeContextTrackId(browseContext, track.id, contextArg)
        return trackToMediaItemWithId(track, contextId, groupTitle)
    }

    fun trackToPlayableMediaItem(track: TrackEntity): MediaItem {
        return trackToMediaItemWithId(track, track.id.toString(), groupTitle = null)
    }

    fun trackToMediaItemWithId(track: TrackEntity, mediaId: String, groupTitle: String?): MediaItem {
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
            append(track.artist)
            val qualityTag = trackFormatQualityBadge(track)
            if (qualityTag.isNotEmpty()) {
                append(" • ").append(qualityTag)
            }
        }
        return MediaItem.Builder()
            .setMediaId(mediaId)
            .setUri(Uri.parse(track.contentUriString))
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(track.title)
                    .setArtist(track.artist)
                    .setAlbumTitle(track.album)
                    .setSubtitle(subtitle)
                    .setGenre(track.genre)
                    .setTrackNumber(track.trackNumber)
                    .setDurationMs(track.durationMs.takeIf { it > 0L })
                    .setIsBrowsable(false)
                    .setIsPlayable(true)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
                    .setArtworkUri(SynapseArtworkProvider.toCarArtworkUri(context, track.albumArtUriString?.toUri()))
                    .setExtras(extras)
                    .build()
            )
            .build()
    }

    fun radioToPlayableMediaItem(station: RadioStationEntity, groupTitle: String? = null): MediaItem {
        val extras = Bundle().apply {
            if (!groupTitle.isNullOrBlank()) {
                putString(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_GROUP_TITLE, groupTitle)
            }
        }
        val subtitle = buildString {
            if (station.country.isNotBlank()) append(station.country) else append("Web Radio")
            if (station.codec.isNotBlank() && station.bitrate > 0) {
                append(" • ").append(station.codec).append(" ").append(station.bitrate).append(" kbps")
            }
        }
        val carArt = SynapseArtworkProvider.toCarArtworkUri(
            context,
            station.favicon?.takeIf { it.isNotBlank() }?.toUri()
        ) ?: SynapseArtworkProvider.resourceUri(context, R.drawable.ic_auto_radio)

        return MediaItem.Builder()
            .setMediaId("${PlaybackService.BROWSE_RADIO_PREFIX}${station.stationuuid}")
            .setUri(station.url.toUri())
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(station.name)
                    .setArtist(subtitle)
                    .setAlbumTitle(station.tags.ifBlank { "Live Stream" })
                    .setSubtitle(subtitle)
                    .setGenre(station.tags.ifBlank { "Web Radio" })
                    .setIsBrowsable(false)
                    .setIsPlayable(true)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_RADIO_STATION)
                    .setArtworkUri(carArt)
                    .setExtras(extras)
                    .build()
            )
            .build()
    }

    fun isHiResTrack(track: TrackEntity): Boolean {
        return track.format.equals("DSD", ignoreCase = true) ||
            (track.isLossless && (track.sampleRate >= 48000 || track.bitDepth >= 24))
    }

    fun trackFormatQualityBadge(track: TrackEntity): String {
        return when {
            track.format.equals("DSD", ignoreCase = true) -> "DSD"
            isHiResTrack(track) && track.bitDepth > 0 && track.sampleRate > 0 -> {
                val khz = if (track.sampleRate % 1000 == 0) (track.sampleRate / 1000).toString() else String.format(Locale.US, "%.1f", track.sampleRate / 1000.0)
                "Hi-Res ${track.bitDepth}bit/${khz}kHz"
            }
            track.isLossless -> track.format.uppercase()
            else -> ""
        }
    }
}
