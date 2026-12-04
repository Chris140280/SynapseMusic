package com.synapsemusic.dev2.data.preferences

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import com.synapsemusic.dev2.model.MusicFolder
import java.io.File
import java.net.URLDecoder

object FolderUriHelper {

    fun createMusicFolder(context: Context, uri: Uri): MusicFolder {
        val (displayName, resolvedPath) = parseTreeUri(context, uri)
        return MusicFolder(
            uriString = uri.toString(),
            displayName = displayName,
            resolvedPath = resolvedPath
        )
    }

    private fun parseTreeUri(context: Context, uri: Uri): Pair<String, String> {
        val docId = try {
            if (DocumentsContract.isTreeUri(uri)) {
                DocumentsContract.getTreeDocumentId(uri)
            } else {
                DocumentsContract.getDocumentId(uri)
            }
        } catch (_: Exception) {
            null
        }

        if (docId != null) {
            val parts = docId.split(":", limit = 2)
            val storageId = parts.firstOrNull() ?: ""
            val rawRelativePath = parts.getOrNull(1)?.trimStart('/') ?: ""
            val relativePath = try {
                URLDecoder.decode(rawRelativePath, "UTF-8")
            } catch (_: Exception) {
                rawRelativePath
            }

            return when {
                storageId.equals("primary", ignoreCase = true) -> {
                    val root = Environment.getExternalStorageDirectory().absolutePath
                    val fullPath = if (relativePath.isNotEmpty()) "$root/$relativePath" else root
                    val folderName = if (relativePath.isNotEmpty()) {
                        relativePath.substringAfterLast('/')
                    } else {
                        "Interner Speicher"
                    }
                    folderName to fullPath
                }
                storageId.isNotEmpty() -> {
                    val fullPath = if (relativePath.isNotEmpty()) {
                        "/storage/$storageId/$relativePath"
                    } else {
                        "/storage/$storageId"
                    }
                    val folderName = if (relativePath.isNotEmpty()) {
                        relativePath.substringAfterLast('/')
                    } else {
                        "SD-Karte ($storageId)"
                    }
                    folderName to fullPath
                }
                else -> {
                    val name = uri.lastPathSegment ?: "Musikordner"
                    name to (uri.path ?: "")
                }
            }
        }

        // Fallback für file:// URIs
        if (uri.scheme == "file") {
            val file = File(uri.path ?: "")
            return file.name.ifBlank { "Musikordner" } to file.absolutePath
        }

        val fallbackName = uri.lastPathSegment?.substringAfterLast(':') ?: "Musikordner"
        return fallbackName to (uri.path ?: "")
    }
}
