package com.synapsemusic.dev2.data.network

import android.content.Context
import android.net.Uri
import androidx.core.net.toUri
import com.synapsemusic.dev2.AppConstants
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class OnlineAlbumMetadata(
    val title: String,
    val artist: String,
    val year: String? = null,
    val genre: String? = null,
    val coverUrl: String? = null,
    val localCoverUri: Uri? = null,
    val source: String = "MusicBrainz / Cover Art Archive"
)

/**
 * Service zum Abrufen von Album-Metadaten und Cover-Bildern aus Open-Source-Quellen
 * (MusicBrainz & Cover Art Archive) sowie iTunes Public API als Fallback.
 */
class AlbumMetadataFetcher(private val context: Context) {

    private val coversDir: File by lazy {
        File(context.filesDir, "covers").apply {
            if (!exists()) mkdirs()
        }
    }

    suspend fun fetchAlbumMetadata(
        albumTitle: String,
        artistName: String,
        albumId: Long
    ): OnlineAlbumMetadata? = withContext(Dispatchers.IO) {
        val cleanAlbum = cleanQuery(albumTitle)
        val cleanArtist = cleanQuery(artistName)

        if (cleanAlbum.isBlank()) return@withContext null

        // 1. Primäre Open-Source-Suche via MusicBrainz & Cover Art Archive
        var result = searchMusicBrainz(cleanAlbum, cleanArtist, albumId)

        // 2. Fallback über Deezer (keyless) — Cover + Basis-Metadaten
        if (result == null || result.localCoverUri == null) {
            val deezer = searchDeezerFallback(cleanAlbum, cleanArtist, albumId)
            if (deezer != null) {
                result = if (result != null) {
                    result.copy(
                        coverUrl = result.coverUrl ?: deezer.coverUrl,
                        localCoverUri = result.localCoverUri ?: deezer.localCoverUri,
                        genre = result.genre ?: deezer.genre,
                        year = result.year ?: deezer.year,
                        source = "${result.source} + Deezer"
                    )
                } else {
                    deezer
                }
            }
        }

        // 3. Sekundäre Fallback-Suche via iTunes Open API (hochauflösende Cover, falls alles andere kein Bild liefert)
        if (result == null || result.localCoverUri == null) {
            val fallback = searchITunesFallback(cleanAlbum, cleanArtist, albumId)
            if (fallback != null) {
                result = if (result != null) {
                    result.copy(
                        coverUrl = result.coverUrl ?: fallback.coverUrl,
                        localCoverUri = result.localCoverUri ?: fallback.localCoverUri,
                        genre = result.genre ?: fallback.genre,
                        year = result.year ?: fallback.year,
                        source = "${result.source} + iTunes Cover Fallback"
                    )
                } else {
                    fallback
                }
            }
        }

        result
    }

    private fun searchMusicBrainz(
        albumTitle: String,
        artistName: String,
        albumId: Long
    ): OnlineAlbumMetadata? {
        return try {
            val queryStr = buildString {
                append("release:\"").append(albumTitle).append("\"")
                if (artistName.isNotBlank() && !artistName.equals("Unbekannter Künstler", ignoreCase = true)) {
                    append(" AND artist:\"").append(artistName).append("\"")
                }
            }
            val encodedQuery = URLEncoder.encode(queryStr, "UTF-8")
            val mbUrl = "https://musicbrainz.org/ws/2/release?query=$encodedQuery&fmt=json&limit=5"

            val conn = (URL(mbUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("User-Agent", "${AppConstants.USER_AGENT} ( https://github.com/chfdev/synapse-music )")
                connectTimeout = 8000
                readTimeout = 8000
            }

            if (conn.responseCode != 200) return null

            val jsonText = conn.inputStream.bufferedReader().use { it.readText() }
            val root = JSONObject(jsonText)
            val releases = root.optJSONArray("releases") ?: return null
            if (releases.length() == 0) return null

            var bestMbid: String? = null
            var releaseTitle: String = albumTitle
            var releaseArtist: String = artistName
            var releaseYear: String? = null
            var genre: String? = null

            for (i in 0 until releases.length()) {
                val rel = releases.getJSONObject(i)
                val mbid = rel.optString("id")
                if (mbid.isNullOrBlank()) continue

                val title = rel.optString("title", albumTitle)
                val dateStr = rel.optString("date", "")
                val year = if (dateStr.length >= 4) dateStr.substring(0, 4) else null

                val artistCredit = rel.optJSONArray("artist-credit")
                val foundArtist = if (artistCredit != null && artistCredit.length() > 0) {
                    artistCredit.getJSONObject(0).optString("name", artistName)
                } else artistName

                val tags = rel.optJSONArray("tags")
                if (tags != null && tags.length() > 0) {
                    val rawTag = tags.getJSONObject(0).optString("name")
                    if (!rawTag.isNullOrBlank()) {
                        genre = rawTag.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
                    }
                }

                bestMbid = mbid
                releaseTitle = title
                releaseArtist = foundArtist
                releaseYear = year
                break
            }

            if (bestMbid == null) return null

            var coverUrl: String? = null
            var localCoverUri: Uri? = null

            val caaResult = fetchCoverArtArchive(bestMbid, albumId)
            if (caaResult != null) {
                coverUrl = caaResult.first
                localCoverUri = caaResult.second
            }

            OnlineAlbumMetadata(
                title = releaseTitle,
                artist = releaseArtist,
                year = releaseYear,
                genre = genre,
                coverUrl = coverUrl,
                localCoverUri = localCoverUri,
                source = "MusicBrainz / Cover Art Archive"
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchCoverArtArchive(mbid: String, albumId: Long): Pair<String, Uri>? {
        return try {
            val caaUrl = "https://coverartarchive.org/release/$mbid"
            val conn = (URL(caaUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("User-Agent", "${AppConstants.USER_AGENT} ( https://github.com/chfdev/synapse-music )")
                connectTimeout = 8000
                readTimeout = 8000
                instanceFollowRedirects = true
            }

            if (conn.responseCode != 200) return null

            val jsonText = conn.inputStream.bufferedReader().use { it.readText() }
            val root = JSONObject(jsonText)
            val images = root.optJSONArray("images") ?: return null

            var selectedUrl: String? = null
            for (i in 0 until images.length()) {
                val imgObj = images.getJSONObject(i)
                val isFront = imgObj.optBoolean("front", false)
                val url = imgObj.optString("image")
                val thumbnails = imgObj.optJSONObject("thumbnails")
                val thumbLarge = thumbnails?.optString("500") ?: thumbnails?.optString("large")

                if (isFront && !url.isNullOrBlank()) {
                    selectedUrl = thumbLarge ?: url
                    break
                }
            }

            if (selectedUrl == null && images.length() > 0) {
                selectedUrl = images.getJSONObject(0).optString("image")
            }

            if (selectedUrl.isNullOrBlank()) return null

            val localUri = downloadAndSaveImage(selectedUrl, albumId)
            Pair(selectedUrl, localUri ?: selectedUrl.toUri())
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Keyless Fallback über die Deezer Public API: Alben-Suche liefert Cover (cover_xl),
     * Release-Jahr und Genre ohne API-Key.
     */
    private fun searchDeezerFallback(
        albumTitle: String,
        artistName: String,
        albumId: Long
    ): OnlineAlbumMetadata? {
        return try {
            val query = buildString {
                append("album:\"").append(albumTitle).append("\"")
                if (artistName.isNotBlank() && !artistName.equals("Unbekannter Künstler", ignoreCase = true)) {
                    append(" artist:\"").append(artistName).append("\"")
                }
            }
            val encodedQuery = URLEncoder.encode(query, "UTF-8")
            val deezerUrl = "https://api.deezer.com/search/album?q=$encodedQuery&limit=3"

            val conn = (URL(deezerUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("User-Agent", AppConstants.USER_AGENT)
                connectTimeout = 8000
                readTimeout = 8000
            }

            if (conn.responseCode != 200) return null

            val jsonText = conn.inputStream.bufferedReader().use { it.readText() }
            val root = JSONObject(jsonText)
            val data = root.optJSONArray("data") ?: return null
            if (data.length() == 0) return null

            val item = data.getJSONObject(0)
            val title = item.optString("title", albumTitle)
            val artist = item.optJSONObject("artist")?.optString("name", artistName) ?: artistName
            val coverXl = item.optString("cover_xl").ifBlank { item.optString("cover_big") }
            val releaseDate = item.optString("release_date", "")
            val year = if (releaseDate.length >= 4) releaseDate.substring(0, 4) else null
            val genreId = item.optInt("genre_id", -1)
            val genre = if (genreId > 0) fetchDeezerGenreName(genreId) else null

            var localCoverUri: Uri? = null
            if (coverXl.isNotBlank()) {
                localCoverUri = downloadAndSaveImage(coverXl, albumId)
            }

            OnlineAlbumMetadata(
                title = title,
                artist = artist,
                year = year,
                genre = genre,
                coverUrl = coverXl.ifBlank { null },
                localCoverUri = localCoverUri ?: coverXl.ifBlank { null }?.let { it.toUri() },
                source = "Deezer API"
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchDeezerGenreName(genreId: Int): String? {
        return try {
            val conn = (URL("https://api.deezer.com/genre/$genreId").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("User-Agent", AppConstants.USER_AGENT)
                connectTimeout = 5000
                readTimeout = 5000
            }
            if (conn.responseCode != 200) return null
            val root = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            root.optString("name").ifBlank { null }
        } catch (_: Exception) {
            null
        }
    }

    private fun searchITunesFallback(
        albumTitle: String,
        artistName: String,
        albumId: Long
    ): OnlineAlbumMetadata? {
        return try {
            val queryTerm = if (artistName.isNotBlank() && !artistName.equals("Unbekannter Künstler", ignoreCase = true)) {
                "$artistName $albumTitle"
            } else {
                albumTitle
            }
            val encodedTerm = URLEncoder.encode(queryTerm, "UTF-8")
            val iTunesUrl = "https://itunes.apple.com/search?entity=album&term=$encodedTerm&limit=3"

            val conn = (URL(iTunesUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 8000
            }

            if (conn.responseCode != 200) return null

            val jsonText = conn.inputStream.bufferedReader().use { it.readText() }
            val root = JSONObject(jsonText)
            val results = root.optJSONArray("results") ?: return null
            if (results.length() == 0) return null

            val item = results.getJSONObject(0)
            val title = item.optString("collectionName", albumTitle)
            val artist = item.optString("artistName", artistName)
            val genre = if (item.has("primaryGenreName")) item.getString("primaryGenreName") else null
            val releaseDate = item.optString("releaseDate", "")
            val year = if (releaseDate.length >= 4) releaseDate.substring(0, 4) else null

            val rawArtwork = if (item.has("artworkUrl100")) item.getString("artworkUrl100") else null
            val highResArtwork = rawArtwork?.replace("100x100bb.jpg", "600x600bb.jpg")

            var localCoverUri: Uri? = null
            if (!highResArtwork.isNullOrBlank()) {
                localCoverUri = downloadAndSaveImage(highResArtwork, albumId)
            }

            OnlineAlbumMetadata(
                title = title,
                artist = artist,
                year = year,
                genre = genre,
                coverUrl = highResArtwork,
                localCoverUri = localCoverUri,
                source = "iTunes Cover API (Fallback)"
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun downloadAndSaveImage(imageUrl: String, albumId: Long): Uri? {
        return try {
            val conn = (URL(imageUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10000
                readTimeout = 10000
                instanceFollowRedirects = true
            }

            if (conn.responseCode != 200) return null

            val destFile = File(coversDir, "album_${albumId}.jpg")
            conn.inputStream.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output)
                }
            }

            Uri.fromFile(destFile)
        } catch (_: Exception) {
            null
        }
    }

    private fun cleanQuery(input: String): String {
        return input.replace(Regex("""\(.*?\)|\[.*?]"""), "").trim()
    }
}
