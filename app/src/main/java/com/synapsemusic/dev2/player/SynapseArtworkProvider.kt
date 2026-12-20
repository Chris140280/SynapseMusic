package com.synapsemusic.dev2.player

import android.content.ContentProvider
import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Binder
import android.os.ParcelFileDescriptor
import android.os.Process
import androidx.annotation.DrawableRes
import androidx.core.net.toUri
import com.synapsemusic.dev2.AppConstants
import java.io.File
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Stellt lokale Cover-Dateien, SAF-URIs und Remote-Senderlogos für Android Auto
 * sicher als `content://`-URIs bereit.
 */
class SynapseArtworkProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun getType(uri: Uri): String = "image/*"

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? {
        if (!mode.startsWith("r")) {
            throw SecurityException("Only read-only mode is supported")
        }
        val appContext = context?.applicationContext ?: return null
        if (!isTrustedCaller(appContext)) {
            throw SecurityException("Artwork provider: untrusted caller uid ${Binder.getCallingUid()}")
        }
        val targetUriString = uri.getQueryParameter(PARAM_URI)
            ?: throw FileNotFoundException("Missing uri parameter")
        val targetUri = targetUriString.toUri()

        return when (uri.path) {
            PATH_PROXY -> openLocalProxy(appContext, targetUri)
            PATH_REMOTE -> openRemoteArtwork(appContext, targetUri)
            else -> throw FileNotFoundException("Unsupported artwork path: ${uri.path}")
        }
    }

    private fun openLocalProxy(context: Context, targetUri: Uri): ParcelFileDescriptor {
        return when (targetUri.scheme) {
            ContentResolver.SCHEME_FILE -> {
                val rawPath = targetUri.path ?: throw FileNotFoundException("Invalid file URI")
                val file = File(rawPath).canonicalFile
                val allowedFilesDir = context.filesDir.canonicalPath
                val allowedCacheDir = context.cacheDir.canonicalPath
                if (!file.path.startsWith(allowedFilesDir) && !file.path.startsWith(allowedCacheDir)) {
                    throw SecurityException("Access denied outside app storage")
                }
                if (!file.exists() || !file.isFile) {
                    throw FileNotFoundException("Artwork file not found")
                }
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            }
            ContentResolver.SCHEME_CONTENT -> {
                if (targetUri.authority == authority(context)) {
                    throw SecurityException("Recursive artwork URI not allowed")
                }
                context.contentResolver.openFileDescriptor(targetUri, "r")
                    ?: copyStreamToCacheAndOpen(context, targetUri)
            }
            else -> throw FileNotFoundException("Unsupported proxy scheme: ${targetUri.scheme}")
        }
    }

    private fun copyStreamToCacheAndOpen(context: Context, targetUri: Uri): ParcelFileDescriptor {
        val cacheDir = File(context.cacheDir, CACHE_FOLDER).apply { if (!exists()) mkdirs() }
        val cacheFile = File(cacheDir, "${sha256(targetUri.toString())}.img")
        if (!cacheFile.exists() || cacheFile.length() == 0L) {
            val tmpFile = File(cacheDir, "${cacheFile.name}.tmp")
            context.contentResolver.openInputStream(targetUri)?.use { input ->
                FileOutputStream(tmpFile).use { output ->
                    input.copyTo(output)
                }
            } ?: throw FileNotFoundException("Cannot open artwork stream")
            tmpFile.renameTo(cacheFile)
        }
        return ParcelFileDescriptor.open(cacheFile, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    private fun openRemoteArtwork(context: Context, remoteUri: Uri): ParcelFileDescriptor {
        val scheme = remoteUri.scheme?.lowercase()
        if (scheme != "http" && scheme != "https") {
            throw SecurityException("Only http/https allowed for remote artwork")
        }

        val cacheDir = File(context.cacheDir, CACHE_FOLDER).apply { if (!exists()) mkdirs() }
        val cacheFile = File(cacheDir, "${sha256(remoteUri.toString())}.img")
        val isFresh = cacheFile.exists() && cacheFile.length() > 0L &&
            (System.currentTimeMillis() - cacheFile.lastModified()) < CACHE_TTL_MS

        if (!isFresh) {
            val tmpFile = File(cacheDir, "${cacheFile.name}.tmp")
            try {
                val conn = (URL(remoteUri.toString()).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 5000
                    readTimeout = 5000
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", AppConstants.USER_AGENT)
                }
                if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                    throw FileNotFoundException("HTTP ${conn.responseCode}")
                }
                conn.inputStream.use { input ->
                    FileOutputStream(tmpFile).use { output ->
                        val buffer = ByteArray(8192)
                        var total = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            total += read
                            if (total > MAX_REMOTE_IMAGE_BYTES) {
                                throw FileNotFoundException("Artwork exceeds size limit")
                            }
                            output.write(buffer, 0, read)
                        }
                    }
                }
                if (tmpFile.length() > 0L) {
                    tmpFile.renameTo(cacheFile)
                } else {
                    tmpFile.delete()
                }
            } catch (e: Exception) {
                tmpFile.delete()
                if (!cacheFile.exists() || cacheFile.length() == 0L) {
                    throw FileNotFoundException("Failed to fetch remote artwork: ${e.message}")
                }
            }
        }

        return ParcelFileDescriptor.open(cacheFile, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    /**
     * Prüft den aufrufenden Binder: eigene App, System-UID oder allowlistete
     * System-/Auto-Pakete. Verhindert, dass beliebige Apps den Provider als
     * Confused Deputy missbrauchen (Datei-Zugriff / Remote-Fetch im App-Namen).
     */
    private fun isTrustedCaller(context: Context): Boolean {
        val callingUid = Binder.getCallingUid()
        if (callingUid == Process.myUid() || callingUid == Process.SYSTEM_UID) return true
        val callerPackages = context.packageManager.getPackagesForUid(callingUid) ?: return false
        return callerPackages.any { it in TRUSTED_CALLER_PACKAGES }
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?
    ): Int = 0

    companion object {
        private const val PATH_PROXY = "/proxy"
        private const val PATH_REMOTE = "/remote"
        private const val PARAM_URI = "uri"
        private const val CACHE_FOLDER = "auto_artwork"
        private const val CACHE_TTL_MS = 7L * 24L * 60L * 60L * 1000L
        private const val MAX_REMOTE_IMAGE_BYTES = 5L * 1024L * 1024L

        /** System-/Auto-Pakete, die Artwork-URIs auflösen dürfen (neben eigener UID + System-UID). */
        private val TRUSTED_CALLER_PACKAGES = setOf(
            "com.google.android.projection.gearhead",    // Android Auto (Phone-Projection)
            "com.google.android.apps.mediashell",         // Android Auto integriert
            "com.google.android.googlequicksearchbox",   // Google Assistant
            "com.android.systemui",                       // System-UI (Media-Notification)
            "com.android.bluetooth"                       // Bluetooth/AVRCP
        )

        fun authority(context: Context): String = "${context.packageName}.artwork"

        fun resourceUri(context: Context, @DrawableRes resId: Int): Uri {
            val resources = context.resources
            return Uri.Builder()
                .scheme(ContentResolver.SCHEME_ANDROID_RESOURCE)
                .authority(resources.getResourcePackageName(resId))
                .appendPath(resources.getResourceTypeName(resId))
                .appendPath(resources.getResourceEntryName(resId))
                .build()
        }

        fun toCarArtworkUri(context: Context, rawUri: Uri?): Uri? {
            if (rawUri == null) return null
            val scheme = rawUri.scheme?.lowercase() ?: return null
            val ownAuthority = authority(context)
            return when (scheme) {
                ContentResolver.SCHEME_ANDROID_RESOURCE -> rawUri
                ContentResolver.SCHEME_CONTENT -> {
                    if (rawUri.authority == "media" || rawUri.authority == ownAuthority) {
                        rawUri
                    } else {
                        Uri.Builder()
                            .scheme(ContentResolver.SCHEME_CONTENT)
                            .authority(ownAuthority)
                            .path(PATH_PROXY)
                            .appendQueryParameter(PARAM_URI, rawUri.toString())
                            .build()
                    }
                }
                ContentResolver.SCHEME_FILE -> {
                    Uri.Builder()
                        .scheme(ContentResolver.SCHEME_CONTENT)
                        .authority(ownAuthority)
                        .path(PATH_PROXY)
                        .appendQueryParameter(PARAM_URI, rawUri.toString())
                        .build()
                }
                "http", "https" -> {
                    Uri.Builder()
                        .scheme(ContentResolver.SCHEME_CONTENT)
                        .authority(ownAuthority)
                        .path(PATH_REMOTE)
                        .appendQueryParameter(PARAM_URI, rawUri.toString())
                        .build()
                }
                else -> null
            }
        }

        private fun sha256(value: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray())
            return digest.joinToString("") { "%02x".format(it) }
        }
    }
}
