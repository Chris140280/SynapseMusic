package com.synapsemusic.dev2.player

import java.net.URLDecoder
import java.net.URLEncoder

enum class BrowseContext(val prefix: String) {
    ALL("all"),
    FAVORITES("fav"),
    HI_RES("hires"),
    MOST_PLAYED("most"),
    ALBUM("album"),
    ARTIST("artist"),
    GENRE("genre"),
    SEARCH("search");

    companion object {
        fun fromPrefix(prefix: String): BrowseContext? = entries.firstOrNull { it.prefix == prefix }
    }
}

data class ParsedTrackMediaId(
    val context: BrowseContext,
    val contextArg: String?,
    val trackId: Long
)

object AndroidAutoMediaHelper {

    private const val CTX_PREFIX = "ctx:"

    fun encodeContextTrackId(
        context: BrowseContext,
        trackId: Long,
        contextArg: String? = null
    ): String {
        return if (contextArg != null) {
            val encodedArg = URLEncoder.encode(contextArg, Charsets.UTF_8.name())
            "$CTX_PREFIX${context.prefix}:$encodedArg:$trackId"
        } else {
            "$CTX_PREFIX${context.prefix}:$trackId"
        }
    }

    fun parseContextTrackId(mediaId: String?): ParsedTrackMediaId? {
        if (mediaId.isNullOrBlank() || !mediaId.startsWith(CTX_PREFIX)) return null
        val body = mediaId.removePrefix(CTX_PREFIX)
        val firstColon = body.indexOf(':')
        if (firstColon <= 0) return null

        val contextKey = body.substring(0, firstColon)
        val context = BrowseContext.fromPrefix(contextKey) ?: return null
        val rest = body.substring(firstColon + 1)

        val lastColon = rest.lastIndexOf(':')
        return if (lastColon >= 0) {
            val encodedArg = rest.substring(0, lastColon)
            val trackId = rest.substring(lastColon + 1).toLongOrNull() ?: return null
            val decodedArg = try {
                URLDecoder.decode(encodedArg, Charsets.UTF_8.name())
            } catch (_: Exception) {
                encodedArg
            }
            ParsedTrackMediaId(context = context, contextArg = decodedArg, trackId = trackId)
        } else {
            val trackId = rest.toLongOrNull() ?: return null
            ParsedTrackMediaId(context = context, contextArg = null, trackId = trackId)
        }
    }

    fun extractTrackId(mediaId: String?): Long? {
        if (mediaId.isNullOrBlank()) return null
        mediaId.toLongOrNull()?.let { return it }
        return parseContextTrackId(mediaId)?.trackId
    }

    fun <T> paginate(items: List<T>, page: Int, pageSize: Int): List<T> {
        if (page < 0 || pageSize <= 0) return items
        val fromIndex = page * pageSize
        if (fromIndex >= items.size) return emptyList()
        val toIndex = minOf(fromIndex + pageSize, items.size)
        return items.subList(fromIndex, toIndex)
    }
}
