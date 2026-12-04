package com.synapsemusic.dev2.data.scanner

import android.content.Context
import android.net.Uri
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel

data class EmbeddedChapter(
    val title: String,
    val startTimeMs: Long,
    val endTimeMs: Long
)

/**
 * Liest eingebettete Kapitel aus MP4/M4B-Dateien (Nero `chpl`-Atom unter `moov/udta/chpl`).
 */
object M4bChapterParser {

    private const val CONTAINER_ATOMS = "moov|udta|trak|mdia|minf|stbl|meta"

    fun extractChapters(context: Context, uri: Uri, totalDurationMs: Long): List<EmbeddedChapter> {
        return try {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                java.io.FileInputStream(pfd.fileDescriptor).use { fis ->
                    parseFromChannel(fis.channel, totalDurationMs)
                }
            } ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun parseFromFile(path: String, totalDurationMs: Long): List<EmbeddedChapter> {
        return try {
            RandomAccessFile(path, "r").use { raf ->
                parseFromChannel(raf.channel, totalDurationMs)
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun parseFromChannel(channel: FileChannel, totalDurationMs: Long): List<EmbeddedChapter> {
        val fileSize = channel.size()
        val chplData = findChplAtom(channel, 0L, fileSize) ?: return emptyList()
        return parseChplPayload(chplData, totalDurationMs)
    }

    fun parseChplPayload(data: ByteArray, totalDurationMs: Long): List<EmbeddedChapter> {
        if (data.size < 9) return emptyList()
        val buf = ByteBuffer.wrap(data).order(ByteOrder.BIG_ENDIAN)
        val version = buf.get().toInt() and 0xFF
        buf.position(4) // skip version(1) + flags(3)

        val count: Int = if (version == 1) {
            if (buf.remaining() < 5) return emptyList()
            buf.getInt() // 4 unknown/reserved bytes in version 1
            buf.get().toInt() and 0xFF
        } else {
            if (buf.remaining() < 1) return emptyList()
            buf.get().toInt() and 0xFF
        }

        if (count <= 0) return emptyList()

        val rawChapters = mutableListOf<Pair<Long, String>>()
        for (i in 0 until count) {
            if (buf.remaining() < 9) break
            // Timestamp is in 100-nanosecond units (10,000 units per ms)
            val timestamp100Ns = buf.getLong()
            val startMs = (timestamp100Ns / 10_000L).coerceAtLeast(0L)
            val titleLen = buf.get().toInt() and 0xFF
            if (buf.remaining() < titleLen) break
            val titleBytes = ByteArray(titleLen)
            buf.get(titleBytes)
            val title = String(titleBytes, Charsets.UTF_8).trim()
                .ifBlank { "Kapitel ${i + 1}" }
            rawChapters.add(startMs to title)
        }

        if (rawChapters.size <= 1) return emptyList()

        val sorted = rawChapters.sortedBy { it.first }
        return sorted.mapIndexed { idx, (startMs, title) ->
            val nextStart = sorted.getOrNull(idx + 1)?.first
            val endMs = when {
                nextStart != null && nextStart > startMs -> nextStart
                totalDurationMs > startMs -> totalDurationMs
                else -> startMs
            }
            EmbeddedChapter(
                title = title,
                startTimeMs = startMs,
                endTimeMs = endMs
            )
        }
    }

    private fun findChplAtom(channel: FileChannel, start: Long, end: Long): ByteArray? {
        var pos = start
        val headerBuf = ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN)
        val extSizeBuf = ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN)
        val typeBytes = ByteArray(4)

        while (pos + 8 <= end) {
            headerBuf.clear()
            channel.position(pos)
            if (readFully(channel, headerBuf) < 8) break
            headerBuf.flip()

            val size32 = headerBuf.getInt().toLong() and 0xFFFFFFFFL
            headerBuf.get(typeBytes)
            val type = String(typeBytes, Charsets.US_ASCII)

            var headerLen = 8L
            var atomSize = size32
            if (size32 == 1L) {
                extSizeBuf.clear()
                if (pos + 16 > end || readFully(channel, extSizeBuf) < 8) break
                extSizeBuf.flip()
                atomSize = extSizeBuf.getLong()
                headerLen = 16L
            } else if (size32 == 0L) {
                atomSize = end - pos
            }

            if (atomSize < headerLen || pos + atomSize > end) break

            val payloadStart = pos + headerLen
            val atomEnd = pos + atomSize

            if (type == "chpl") {
                val payloadLen = (atomEnd - payloadStart).toInt()
                if (payloadLen in 9..1_048_576) {
                    val dataBuf = ByteBuffer.allocate(payloadLen)
                    channel.position(payloadStart)
                    if (readFully(channel, dataBuf) == payloadLen) {
                        return dataBuf.array()
                    }
                }
                return null
            }

            if (type == "meta") {
                // FullBox has 4 bytes version/flags before child boxes
                if (payloadStart + 4 < atomEnd) {
                    findChplAtom(channel, payloadStart + 4, atomEnd)?.let { return it }
                }
            } else if (type in CONTAINER_ATOMS.split("|")) {
                findChplAtom(channel, payloadStart, atomEnd)?.let { return it }
            }

            pos = atomEnd
        }
        return null
    }

    private fun readFully(channel: FileChannel, buffer: ByteBuffer): Int {
        var total = 0
        while (buffer.hasRemaining()) {
            val read = channel.read(buffer)
            if (read <= 0) break
            total += read
        }
        return total
    }
}
