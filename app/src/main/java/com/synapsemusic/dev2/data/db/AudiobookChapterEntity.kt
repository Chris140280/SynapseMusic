package com.synapsemusic.dev2.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.synapsemusic.dev2.model.AudiobookChapter

@Entity(
    tableName = "audiobook_chapters",
    foreignKeys = [
        ForeignKey(
            entity = AudiobookEntity::class,
            parentColumns = ["id"],
            childColumns = ["audiobookId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["audiobookId"])]
)
data class AudiobookChapterEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val audiobookId: Long,
    val title: String,
    val fileName: String,
    val contentUriString: String,
    val chapterNumber: Int,
    val startTimeMs: Long = 0L,
    val endTimeMs: Long = 0L,
    val durationMs: Long = 0L,
    val isCompleted: Boolean = false,
    val sortIndex: Int = 0
) {
    fun toDomainModel(): AudiobookChapter = AudiobookChapter(
        id = id,
        audiobookId = audiobookId,
        title = title,
        fileName = fileName,
        contentUriString = contentUriString,
        chapterNumber = chapterNumber,
        startTimeMs = startTimeMs,
        endTimeMs = endTimeMs,
        durationMs = durationMs,
        isCompleted = isCompleted,
        sortIndex = sortIndex
    )
}
