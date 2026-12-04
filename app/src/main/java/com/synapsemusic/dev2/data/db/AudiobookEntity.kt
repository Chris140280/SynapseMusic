package com.synapsemusic.dev2.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.synapsemusic.dev2.model.Audiobook
import com.synapsemusic.dev2.model.ChapterSortOrder

@Entity(tableName = "audiobooks")
data class AudiobookEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val author: String,
    val coverUriString: String? = null,
    val folderUriString: String? = null,
    val sortOrder: String = ChapterSortOrder.CHAPTER_NUMBER.name,
    val currentChapterId: Long? = null,
    val currentChapterIndex: Int = 0,
    val currentPositionMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val totalDurationMs: Long = 0L,
    val chapterCount: Int = 0,
    val lastPlayedAt: Long = 0L,
    val dateAdded: Long = System.currentTimeMillis()
) {
    fun toDomainModel(): Audiobook = Audiobook(
        id = id,
        title = title,
        author = author,
        coverUriString = coverUriString,
        folderUriString = folderUriString,
        sortOrder = runCatching { ChapterSortOrder.valueOf(sortOrder) }
            .getOrDefault(ChapterSortOrder.CHAPTER_NUMBER),
        currentChapterId = currentChapterId,
        currentChapterIndex = currentChapterIndex,
        currentPositionMs = currentPositionMs,
        playbackSpeed = playbackSpeed,
        totalDurationMs = totalDurationMs,
        chapterCount = chapterCount,
        lastPlayedAt = lastPlayedAt,
        dateAdded = dateAdded
    )
}
