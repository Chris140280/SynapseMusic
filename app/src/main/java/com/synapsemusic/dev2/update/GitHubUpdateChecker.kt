package com.synapsemusic.dev2.update

import com.synapsemusic.dev2.AppConstants
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class GitHubRelease(
    val tagName: String,
    val versionName: String,
    val name: String,
    val body: String,
    val publishedAt: String,
    val apkDownloadUrl: String?,
    val apkSizeBytes: Long
)

sealed class UpdateCheckResult {
    data class UpdateAvailable(val release: GitHubRelease, val currentVersion: String) : UpdateCheckResult()
    object UpToDate : UpdateCheckResult()
    data class Error(val message: String) : UpdateCheckResult()
}

object GitHubUpdateChecker {

    private const val REPO_OWNER = "Chris140280"
    private const val REPO_NAME = "SynapseMusic"
    private const val API_URL = "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/releases/latest"

    suspend fun checkForUpdate(currentVersionName: String): UpdateCheckResult = withContext(Dispatchers.IO) {
        try {
            val conn = (URL(API_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", AppConstants.USER_AGENT)
            }

            if (conn.responseCode == HttpURLConnection.HTTP_NOT_FOUND) {
                return@withContext UpdateCheckResult.Error("Kein Release gefunden")
            }
            if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                return@withContext UpdateCheckResult.Error("GitHub API: HTTP ${conn.responseCode}")
            }

            val json = conn.inputStream.bufferedReader().use { it.readText() }
            val root = JSONObject(json)

            val tagName = root.optString("tag_name", "")
            val releaseName = root.optString("name", tagName)
            val body = root.optString("body", "")
            val publishedAt = root.optString("published_at", "")

            // Version aus Tag extrahieren (z.B. "v1.0.14" -> "1.0.14")
            val versionName = tagName.removePrefix("v").removePrefix("V").trim()

            // APK-Asset suchen (bevorzugt *.apk, release nicht debug)
            var apkUrl: String? = null
            var apkSize = 0L
            val assets = root.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.getJSONObject(i)
                    val name = asset.optString("name", "").lowercase()
                    val url = asset.optString("browser_download_url", "")
                    if (name.endsWith(".apk") && !name.contains("debug") && url.isNotBlank()) {
                        apkUrl = url
                        apkSize = asset.optLong("size", 0L)
                        break
                    }
                }
                // Fallback: erstes APK-Asset
                if (apkUrl == null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.getJSONObject(i)
                        val name = asset.optString("name", "").lowercase()
                        val url = asset.optString("browser_download_url", "")
                        if (name.endsWith(".apk") && url.isNotBlank()) {
                            apkUrl = url
                            apkSize = asset.optLong("size", 0L)
                            break
                        }
                    }
                }
            }

            if (versionName.isBlank()) {
                return@withContext UpdateCheckResult.Error("Ungültiger Release-Tag: $tagName")
            }

            return@withContext if (isNewerVersion(versionName, currentVersionName)) {
                UpdateCheckResult.UpdateAvailable(
                    release = GitHubRelease(
                        tagName = tagName,
                        versionName = versionName,
                        name = releaseName.ifBlank { tagName },
                        body = body,
                        publishedAt = publishedAt,
                        apkDownloadUrl = apkUrl,
                        apkSizeBytes = apkSize
                    ),
                    currentVersion = currentVersionName
                )
            } else {
                UpdateCheckResult.UpToDate
            }
        } catch (e: Exception) {
            UpdateCheckResult.Error(e.localizedMessage ?: "Netzwerkfehler")
        }
    }

    /**
     * SemVer-Vergleich: true wenn [candidate] neuer als [current] ist.
     * Unterstützt "1.0.13", "1.0.13-beta", "v1.0.13".
     */
    fun isNewerVersion(candidate: String, current: String): Boolean {
        val c = parseVersion(candidate)
        val b = parseVersion(current)
        if (c == null || b == null) {
            if (c == null && b == null) {
                // Beide Seiten unparsebar: nur bei unterschiedlichem String ein Update anbieten
                val cleanedCandidate = candidate.trim().removePrefix("v").removePrefix("V")
                val cleanedCurrent = current.trim().removePrefix("v").removePrefix("V")
                return cleanedCandidate.isNotBlank() && cleanedCandidate != cleanedCurrent
            }
            // Genau eine Seite unparsebar: parsebarer Kandidat gegen unbekannte
            // installierte Version -> Update anbieten; unparsebarer Kandidat -> nicht.
            return c != null
        }
        return compareVersions(c, b) > 0
    }

    private fun parseVersion(version: String): IntArray? {
        // Extrahiert die erste numerische Versionsfolge,
        // z.B. "v1.0.22-beta" -> [1, 0, 22], "release-2" -> [2]
        val numeric = Regex("\\d+(?:\\.\\d+)*").find(version)?.value ?: return null
        val parts = numeric.split(".")
        return try {
            IntArray(parts.size) { idx -> parts[idx].toIntOrNull() ?: return null }
        } catch (_: Exception) {
            null
        }
    }

    private fun compareVersions(a: IntArray, b: IntArray): Int {
        val max = maxOf(a.size, b.size)
        for (i in 0 until max) {
            val av = a.getOrElse(i) { 0 }
            val bv = b.getOrElse(i) { 0 }
            if (av != bv) return av.compareTo(bv)
        }
        return 0
    }
}
