package com.synapsemusic.dev2.data.network

import android.content.Context
import android.net.Uri
import androidx.core.content.edit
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
import java.security.MessageDigest

/**
 * Lädt Artist-Bilder von keyless erreichbaren Quellen:
 * 1. Deezer Public API (Artist-Suche, picture_xl)
 * 2. Wikimedia Commons (API-Suche nach "File:<Artist>", Thumbnail 600px)
 *
 * Heruntergeladene Bilder landen in filesDir/artists und werden über
 * SharedPreferences gecacht (Artist-Name -> lokale Uri).
 */
class ArtistImageFetcher(private val context: Context) {

    private val prefs by lazy {
        context.getSharedPreferences("synapse_artist_images", Context.MODE_PRIVATE)
    }

    private val artistsDir: File by lazy {
        File(context.filesDir, "artists").apply {
            if (!exists()) mkdirs()
        }
    }

    /** Liefert ein gecachertes lokales Artist-Bild, falls bereits heruntergeladen. */
    fun getCachedArtistImage(artistName: String): Uri? {
        if (artistName.isBlank() || artistName.equals("Unbekannter Künstler", ignoreCase = true)) return null
        val key = cacheKey(artistName)
        val uriStr = prefs.getString(key, null) ?: return null
        val file = File(artistsDir, fileNameFor(artistName))
        return if (file.exists()) Uri.fromFile(file) else uriStr.toUri()
    }

    suspend fun fetchArtistImage(artistName: String): Uri? = withContext(Dispatchers.IO) {
        if (artistName.isBlank() || artistName.equals("Unbekannter Künstler", ignoreCase = true)) return@withContext null

        getCachedArtistImage(artistName)?.let { return@withContext it }

        val deezerUri = searchDeezerArtist(artistName)
        if (deezerUri != null) {
            cache(artistName, deezerUri)
            return@withContext deezerUri
        }

        val commonsUri = searchWikimediaCommons(artistName)
        if (commonsUri != null) {
            cache(artistName, commonsUri)
            return@withContext commonsUri
        }

        null
    }

    private fun searchDeezerArtist(artistName: String): Uri? {
        return try {
            val encoded = URLEncoder.encode("artist:\"$artistName\"", "UTF-8")
            val url = "https://api.deezer.com/search/artist?q=$encoded&limit=1"
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("User-Agent", AppConstants.USER_AGENT)
                connectTimeout = 8000
                readTimeout = 8000
            }
            if (conn.responseCode != 200) return null
            val root = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val data = root.optJSONArray("data") ?: return null
            if (data.length() == 0) return null
            val artist = data.getJSONObject(0)
            val name = artist.optString("name")
            // Nur akzeptieren, wenn der Name halbwegs passt (Deezer matcht sonst zu locker)
            if (name.isNotBlank() && !name.equals(artistName, ignoreCase = true)) return null
            val picture = artist.optString("picture_xl").ifBlank { artist.optString("picture_big") }
            if (picture.isBlank()) return null
            downloadAndSave(picture, artistName)
        } catch (_: Exception) {
            null
        }
    }

    private fun searchWikimediaCommons(artistName: String): Uri? {
        return try {
            val query = "File:$artistName musician OR singer OR band"
            val encoded = URLEncoder.encode(query, "UTF-8")
            val url = "https://commons.wikimedia.org/w/api.php?action=query" +
                "&generator=search&gsrsearch=$encoded&gsrnamespace=6&gsrlimit=8" +
                "&prop=imageinfo&iiprop=url%7Csize&iiurlwidth=600&format=json"
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("User-Agent", "${AppConstants.USER_AGENT} ( https://github.com/chfdev/synapse-music )")
                connectTimeout = 8000
                readTimeout = 8000
            }
            if (conn.responseCode != 200) return null
            val root = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val pages = root.optJSONObject("query")?.optJSONObject("pages") ?: return null

            val candidates = mutableListOf<Pair<Int, String>>()
            val keys = pages.keys()
            while (keys.hasNext()) {
                val page = pages.getJSONObject(keys.next())
                val title = page.optString("title", "")
                if (!title.startsWith("File:", ignoreCase = true)) continue
                // Bevorzugt: Bild im Querformat und mindestens 300px breit
                val info = page.optJSONArray("imageinfo")?.optJSONObject(0) ?: continue
                val width = info.optInt("width", 0)
                val height = info.optInt("height", 0)
                val thumbUrl = info.optString("thumburl").ifBlank { info.optString("url") }
                if (thumbUrl.isBlank()) continue
                if (width in 300..4000 && width >= height) {
                    candidates.add(Pair(0, thumbUrl))
                } else {
                    candidates.add(Pair(1, thumbUrl))
                }
            }
            candidates.sortBy { it.first }
            for ((_, thumbUrl) in candidates) {
                val uri = downloadAndSave(thumbUrl, artistName)
                if (uri != null) return uri
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun downloadAndSave(imageUrl: String, artistName: String): Uri? {
        return try {
            val conn = (URL(imageUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("User-Agent", "${AppConstants.USER_AGENT} ( https://github.com/chfdev/synapse-music )")
                connectTimeout = 10000
                readTimeout = 10000
                instanceFollowRedirects = true
            }
            if (conn.responseCode != 200) return null
            val destFile = File(artistsDir, fileNameFor(artistName))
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

    private fun cache(artistName: String, uri: Uri) {
        prefs.edit { putString(cacheKey(artistName), uri.toString()) }
    }

    private fun cacheKey(artistName: String): String = "artist_${fileNameFor(artistName)}"

    private fun fileNameFor(artistName: String): String {
        val digest = MessageDigest.getInstance("MD5").digest(artistName.lowercase().trim().toByteArray())
        return digest.joinToString("") { "%02x".format(it) } + ".jpg"
    }
}
