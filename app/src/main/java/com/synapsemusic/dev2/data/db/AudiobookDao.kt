package com.synapsemusic.dev2.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AudiobookDao {

    @Query("SELECT * FROM audiobooks ORDER BY CASE WHEN lastPlayedAt > 0 THEN 0 ELSE 1 END, lastPlayedAt DESC, dateAdded DESC, title ASC")
    fun getAllAudiobooks(): Flow<List<AudiobookEntity>>

    @Query("SELECT * FROM audiobooks ORDER BY lastPlayedAt DESC, title ASC")
    fun getAllAudiobooksSync(): List<AudiobookEntity>

    @Query("SELECT * FROM audiobooks WHERE id = :bookId LIMIT 1")
    fun getAudiobookByIdSync(bookId: Long): AudiobookEntity?

    @Query("SELECT * FROM audiobooks WHERE folderUriString = :folderUriString LIMIT 1")
    fun getAudiobookByFolderUriSync(folderUriString: String): AudiobookEntity?

    @Query("SELECT * FROM audiobook_chapters WHERE audiobookId = :bookId ORDER BY sortIndex ASC, chapterNumber ASC, id ASC")
    fun getChaptersForBook(bookId: Long): Flow<List<AudiobookChapterEntity>>

    @Query("SELECT * FROM audiobook_chapters WHERE audiobookId = :bookId ORDER BY sortIndex ASC, chapterNumber ASC, id ASC")
    fun getChaptersForBookSync(bookId: Long): List<AudiobookChapterEntity>

    @Query("SELECT * FROM audiobook_chapters WHERE id = :chapterId LIMIT 1")
    fun getChapterByIdSync(chapterId: Long): AudiobookChapterEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertAudiobook(book: AudiobookEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertChapters(chapters: List<AudiobookChapterEntity>): List<Long>

    @Query("UPDATE audiobooks SET sortOrder = :sortOrder WHERE id = :bookId")
    fun updateSortOrder(bookId: Long, sortOrder: String)

    @Query("UPDATE audiobook_chapters SET sortIndex = :sortIndex WHERE id = :chapterId")
    fun updateChapterSortIndex(chapterId: Long, sortIndex: Int)

    @Query("UPDATE audiobooks SET title = :title, author = :author WHERE id = :bookId")
    fun updateBookMetadata(bookId: Long, title: String, author: String)

    @Query("UPDATE audiobooks SET totalDurationMs = :totalDurationMs, chapterCount = :chapterCount, coverUriString = COALESCE(:coverUriString, coverUriString) WHERE id = :bookId")
    fun updateBookStats(bookId: Long, totalDurationMs: Long, chapterCount: Int, coverUriString: String?)

    @Query("UPDATE audiobooks SET currentChapterId = :chapterId, currentChapterIndex = :chapterIndex, currentPositionMs = :positionMs, lastPlayedAt = :lastPlayedAt WHERE id = :bookId")
    fun updatePlaybackProgress(bookId: Long, chapterId: Long, chapterIndex: Int, positionMs: Long, lastPlayedAt: Long)

    @Query("UPDATE audiobooks SET playbackSpeed = :speed WHERE id = :bookId")
    fun updatePlaybackSpeed(bookId: Long, speed: Float)

    @Query("UPDATE audiobook_chapters SET isCompleted = :completed WHERE id = :chapterId")
    fun setChapterCompleted(chapterId: Long, completed: Boolean)

    @Query("DELETE FROM audiobooks WHERE id = :bookId")
    fun deleteAudiobook(bookId: Long)
}
