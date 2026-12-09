package com.synapsemusic.dev2.data.network

import com.synapsemusic.dev2.AppConstants
import com.synapsemusic.dev2.model.RadioStation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

class RadioBrowserApi {

    private val apiHosts = listOf(
        "https://de1.api.radio-browser.info",
        "https://nl1.api.radio-browser.info",
        "https://at1.api.radio-browser.info",
        "https://fr1.api.radio-browser.info"
    )

    suspend fun getTopVotedStations(limit: Int = 60): List<RadioStation> = withContext(Dispatchers.IO) {
        val endpoint = "/json/stations/topvote/$limit?hidebroken=true"
        fetchStations(endpoint)
    }

    suspend fun searchStations(query: String = "", tag: String = "", limit: Int = 60): List<RadioStation> = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        val cleanTag = tag.trim()
        val encodedQuery = URLEncoder.encode(cleanQuery, "UTF-8")
        val encodedTag = URLEncoder.encode(cleanTag, "UTF-8")

        when {
            cleanQuery.isNotEmpty() && cleanTag.isNotEmpty() -> {
                val endpoint = "/json/stations/search?name=$encodedQuery&tag=$encodedTag&limit=$limit&hidebroken=true&order=votes&reverse=true"
                fetchStations(endpoint)
            }
            cleanQuery.isNotEmpty() -> {
                val nameEndpoint = "/json/stations/search?name=$encodedQuery&limit=$limit&hidebroken=true&order=votes&reverse=true"
                val nameMatches = fetchStations(nameEndpoint)
                if (nameMatches.size >= 15) {
                    nameMatches
                } else {
                    val tagEndpoint = "/json/stations/search?tag=$encodedQuery&limit=$limit&hidebroken=true&order=votes&reverse=true"
                    val tagMatches = runCatching { fetchStations(tagEndpoint) }.getOrDefault(emptyList())
                    (nameMatches + tagMatches).distinctBy { it.stationuuid }.take(limit)
                }
            }
            cleanTag.isNotEmpty() -> {
                val endpoint = "/json/stations/search?tag=$encodedTag&limit=$limit&hidebroken=true&order=votes&reverse=true"
                fetchStations(endpoint)
            }
            else -> {
                val endpoint = "/json/stations/topvote/$limit?hidebroken=true"
                fetchStations(endpoint)
            }
        }
    }

    suspend fun resolvePlaylistUrlIfNeeded(rawUrl: String): String = withContext(Dispatchers.IO) {
        val lower = rawUrl.lowercase().substringBefore("?")
        if (!lower.endsWith(".pls") && !lower.endsWith(".m3u")) {
            return@withContext rawUrl
        }
        try {
            val connection = (URL(rawUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 3000
                readTimeout = 3000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", AppConstants.USER_AGENT)
            }
            if (connection.responseCode == HttpURLConnection.HTTP_OK) {
                val body = connection.inputStream.bufferedReader().use { it.readText() }
                val extracted = extractStreamUrlFromPlaylist(body)
                if (extracted != null) return@withContext extracted
            }
        } catch (_: Exception) {
            // Fall back to original URL if playlist fetch fails
        }
        rawUrl
    }

    internal fun extractStreamUrlFromPlaylist(content: String): String? {
        for (rawLine in content.lineSequence()) {
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            if (line.startsWith("File", ignoreCase = true) && line.contains("=")) {
                val candidate = line.substringAfter("=").trim()
                if (candidate.startsWith("http://") || candidate.startsWith("https://")) {
                    return candidate
                }
            } else if (line.startsWith("http://") || line.startsWith("https://")) {
                return line
            }
        }
        return null
    }

    private fun fetchStations(path: String): List<RadioStation> {
        var lastError: Exception? = null
        for (host in apiHosts) {
            try {
                val url = URL("$host$path")
                val connection = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 8000
                    readTimeout = 8000
                    setRequestProperty("User-Agent", AppConstants.USER_AGENT)
                    setRequestProperty("Accept", "application/json")
                }

                val code = connection.responseCode
                if (code == HttpURLConnection.HTTP_OK) {
                    val responseText = connection.inputStream.bufferedReader().use { it.readText() }
                    return parseStationsJson(responseText)
                } else {
                    lastError = IOException("HTTP $code from $host")
                }
            } catch (e: Exception) {
                lastError = e
            }
        }
        throw lastError ?: IOException("Alle Radio-Browser API-Server nicht erreichbar")
    }

    internal fun parseStationsJson(jsonText: String): List<RadioStation> {
        val stations = mutableListOf<RadioStation>()
        val jsonArray = JSONArray(jsonText)
        for (i in 0 until jsonArray.length()) {
            val obj = jsonArray.getJSONObject(i)
            val uuid = obj.optString("stationuuid")
            val name = obj.optString("name").trim()
            val url = obj.optString("url_resolved").ifEmpty { obj.optString("url") }.trim()

            if (uuid.isNotBlank() && name.isNotBlank() && url.startsWith("http")) {
                val favicon = obj.optString("favicon").takeIf { it.startsWith("http") }
                val tags = obj.optString("tags")
                val country = obj.optString("country")
                val codec = obj.optString("codec")
                val bitrate = obj.optInt("bitrate", 0)
                val votes = obj.optInt("votes", 0)

                stations.add(
                    RadioStation(
                        stationuuid = uuid,
                        name = name,
                        url = url,
                        favicon = favicon,
                        tags = tags,
                        country = country,
                        codec = codec,
                        bitrate = bitrate,
                        votes = votes
                    )
                )
            }
        }
        return stations
    }
}
