package com.synapsemusic.dev2

import com.synapsemusic.dev2.data.scanner.M4bChapterParser
import com.synapsemusic.dev2.model.AudiobookChapter
import com.synapsemusic.dev2.model.ChapterSortOrder
import com.synapsemusic.dev2.model.ChapterSorter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream

@RunWith(JUnit4::class)
class AudiobookTest {

    @Test
    fun chapterNumberExtractionFromTitleAndFileName() {
        val num1 = ChapterSorter.extractChapterNumber("Kapitel 05: Die Entdeckung", "track05.mp3")
        assertEquals(5, num1)

        val num2 = ChapterSorter.extractChapterNumber("Unbekannter Titel", "Chapter 12 - Adventure.m4b")
        assertEquals(12, num2)

        val num3 = ChapterSorter.extractChapterNumber("Track 3", "03_file.mp3")
        assertEquals(3, num3)

        val num4 = ChapterSorter.extractChapterNumber("Das Geheimnis", "bonus_track.mp3")
        assertEquals(Int.MAX_VALUE, num4)
    }

    @Test
    fun chapterSortingOrders() {
        val chapters = listOf(
            AudiobookChapter(id = 1, audiobookId = 1, title = "Kapitel 3", fileName = "03.mp3", contentUriString = "uri3", chapterNumber = 3),
            AudiobookChapter(id = 2, audiobookId = 1, title = "Kapitel 1", fileName = "01.mp3", contentUriString = "uri1", chapterNumber = 1),
            AudiobookChapter(id = 3, audiobookId = 1, title = "Kapitel 2", fileName = "02.mp3", contentUriString = "uri2", chapterNumber = 2)
        )

        val sortedByNumber = ChapterSorter.sortChapters(chapters, ChapterSortOrder.CHAPTER_NUMBER)
        assertEquals(listOf("Kapitel 1", "Kapitel 2", "Kapitel 3"), sortedByNumber.map { it.title })

        val sortedTitleAsc = ChapterSorter.sortChapters(chapters, ChapterSortOrder.TITLE_ASC)
        assertEquals(listOf("Kapitel 1", "Kapitel 2", "Kapitel 3"), sortedTitleAsc.map { it.title })

        val reversed = ChapterSorter.sortChapters(chapters, ChapterSortOrder.REVERSE)
        assertEquals(listOf("Kapitel 3", "Kapitel 2", "Kapitel 1"), reversed.map { it.title })
    }

    @Test
    fun calculateProgressMultiChapterAndSingleFile() {
        val chapters = listOf(
            AudiobookChapter(id = 1, audiobookId = 1, title = "Ch 1", fileName = "f1.mp3", contentUriString = "uri", chapterNumber = 1, durationMs = 60000L),
            AudiobookChapter(id = 2, audiobookId = 1, title = "Ch 2", fileName = "f2.mp3", contentUriString = "uri", chapterNumber = 2, durationMs = 120000L)
        )

        // Halfway through chapter 2 (30s = 30000ms in chapter 2)
        val (elapsed, total) = ChapterSorter.calculateProgress(chapters, currentChapterIndex = 1, currentPositionMs = 30000L)
        assertEquals(180000L, total)
        assertEquals(90000L, elapsed)
    }

    @Test
    fun m4bChapterParserChplPayloadExtraction() {
        // Build a mock `chpl` atom payload (Version 0):
        // version (1 byte) + flags (3 bytes) + count (1 byte)
        // for each item: uint64 timestamp (100-ns units), uint8 titleLen, string title
        val baos = ByteArrayOutputStream()
        val dos = DataOutputStream(baos)

        dos.writeByte(0) // version
        dos.writeByte(0) // flags
        dos.writeByte(0)
        dos.writeByte(0)
        dos.writeByte(2) // 2 chapters

        // Chapter 1: 0ms timestamp, title "Einführung"
        dos.writeLong(0L)
        val title1 = "Einführung".toByteArray(Charsets.UTF_8)
        dos.writeByte(title1.size)
        dos.write(title1)

        // Chapter 2: 60,000ms = 600,000,000 in 100-ns units, title "Kapitel 1"
        dos.writeLong(600_000_000L)
        val title2 = "Kapitel 1".toByteArray(Charsets.UTF_8)
        dos.writeByte(title2.size)
        dos.write(title2)

        dos.flush()

        val parsed = M4bChapterParser.parseChplPayload(baos.toByteArray(), totalDurationMs = 180000L)
        assertEquals(2, parsed.size)
        assertEquals("Einführung", parsed[0].title)
        assertEquals(0L, parsed[0].startTimeMs)
        assertEquals(60000L, parsed[0].endTimeMs)

        assertEquals("Kapitel 1", parsed[1].title)
        assertEquals(60000L, parsed[1].startTimeMs)
        assertEquals(180000L, parsed[1].endTimeMs)
    }
}
