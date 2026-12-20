package com.synapsemusic.dev2.data.repository

import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.core.net.toUri
import com.synapsemusic.dev2.data.db.AudiobookChapterEntity
import com.synapsemusic.dev2.data.db.AudiobookDao
import com.synapsemusic.dev2.data.db.AudiobookEntity
import com.synapsemusic.dev2.data.scanner.M4bChapterParser
import com.synapsemusic.dev2.model.Audiobook
import com.synapsemusic.dev2.model.AudiobookChapter
import com.synapsemusic.dev2.model.ChapterSortOrder
import com.synapsemusic.dev2.model.ChapterSorter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

class AudiobookRepository(
    private val dao: AudiobookDao,
    private val context: Context
) {
    private val supportedExtensions = setOf(
        "m4b", "m4a", "mp3", "aac", "flac", "ogg", "opus", "wav", "wma", "aif", "aiff"
    )

    private val mp4ChapterExtensions = setOf("m4b", "mp4", "m4a")

    val allAudiobooks: Flow<List<Audiobook>> = dao.getAllAudiobooks().map { list ->
        list.map { it.toDomainModel() }
    }

    fun chaptersForBook(bookId: Long): Flow<List<AudiobookChapter>> {
        return dao.getChaptersForBook(bookId).map { list ->
            list.map { it.toDomainModel() }
        }
    }

    suspend fun getBookByIdSync(bookId: Long): Audiobook? = withContext(Dispatchers.IO) {
        dao.getAudiobookByIdSync(bookId)?.toDomainModel()
    }

    suspend fun getChaptersForBookSync(bookId: Long): List<AudiobookChapter> = withContext(Dispatchers.IO) {
        dao.getChaptersForBookSync(bookId).map { it.toDomainModel() }
    }

    suspend fun importFromFolderUri(treeUri: Uri): Result<List<Audiobook>> = withContext(Dispatchers.IO) {
        try {
            takePersistablePermission(treeUri)
            val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val rootTitle = queryDocumentDisplayName(treeUri, rootDocId)
                ?: treeUri.lastPathSegment?.substringAfterLast(':')
                ?: "Hörbuch"

            val directFiles = mutableListOf<DiscoveredFile>()
            val subfolderGroups = mutableMapOf<String, MutableList<DiscoveredFile>>()

            val rootChildrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, rootDocId)
            val rootChildren = queryChildren(treeUri, rootChildrenUri)

            for (entry in rootChildren) {
                if (entry.isDirectory) {
                    val subFiles = mutableListOf<DiscoveredFile>()
                    collectAudioFilesRecursive(treeUri, entry.documentId, subFiles, depth = 0)
                    if (subFiles.isNotEmpty()) {
                        subfolderGroups[entry.displayName] = subFiles
                    }
                } else if (isSupportedAudio(entry.displayName, entry.mimeType)) {
                    directFiles.add(entry)
                }
            }

            val importedBooks = mutableListOf<Audiobook>()

            if (directFiles.isNotEmpty()) {
                val book = createOrUpdateBookFromFiles(
                    files = directFiles,
                    defaultTitle = rootTitle,
                    customTitle = null,
                    customAuthor = null,
                    folderUriString = treeUri.toString()
                )
                if (book != null) importedBooks.add(book)
            }

            for ((subName, files) in subfolderGroups) {
                val subTreeKey = "${treeUri}#$subName"
                val book = createOrUpdateBookFromFiles(
                    files = files,
                    defaultTitle = subName,
                    customTitle = null,
                    customAuthor = null,
                    folderUriString = subTreeKey
                )
                if (book != null) importedBooks.add(book)
            }

            if (importedBooks.isEmpty()) {
                Result.failure(IllegalStateException("Keine unterstützten Hörbuchdateien im ausgewählten Ordner gefunden."))
            } else {
                Result.success(importedBooks)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun importFromFileUris(
        uris: List<Uri>,
        customTitle: String? = null,
        customAuthor: String? = null
    ): Result<Audiobook> = withContext(Dispatchers.IO) {
        try {
            if (uris.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("Keine Dateien ausgewählt."))
            }

            val discovered = uris.mapNotNull { uri ->
                takePersistablePermission(uri)
                val displayName = queryUriFileName(uri)
                val mimeType = context.contentResolver.getType(uri) ?: ""
                if (isSupportedAudio(displayName, mimeType)) {
                    DiscoveredFile(
                        uri = uri,
                        documentId = uri.toString(),
                        displayName = displayName,
                        mimeType = mimeType,
                        isDirectory = false
                    )
                } else {
                    null
                }
            }

            if (discovered.isEmpty()) {
                return@withContext Result.failure(IllegalStateException("Keine unterstützten Audiodateien ausgewählt."))
            }

            val fallbackTitle = discovered.first().displayName.substringBeforeLast('.')
                .ifBlank { "Importiertes Hörbuch" }

            val book = createOrUpdateBookFromFiles(
                files = discovered,
                defaultTitle = fallbackTitle,
                customTitle = customTitle?.trim()?.takeIf { it.isNotBlank() },
                customAuthor = customAuthor?.trim()?.takeIf { it.isNotBlank() },
                folderUriString = null
            ) ?: return@withContext Result.failure(IllegalStateException("Hörbuch konnte nicht importiert werden."))

            Result.success(book)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun addChaptersToBook(bookId: Long, uris: List<Uri>): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val book = dao.getAudiobookByIdSync(bookId)
                ?: return@withContext Result.failure(IllegalStateException("Hörbuch nicht gefunden."))
            val existingChapters = dao.getChaptersForBookSync(bookId)
            val existingUris = existingChapters.map { it.contentUriString }.toSet()

            val discovered = uris.mapNotNull { uri ->
                takePersistablePermission(uri)
                val displayName = queryUriFileName(uri)
                val mimeType = context.contentResolver.getType(uri) ?: ""
                if (uri.toString() !in existingUris && isSupportedAudio(displayName, mimeType)) {
                    DiscoveredFile(
                        uri = uri,
                        documentId = uri.toString(),
                        displayName = displayName,
                        mimeType = mimeType,
                        isDirectory = false
                    )
                } else null
            }

            if (discovered.isEmpty()) {
                return@withContext Result.success(0)
            }

            val parsedNew = buildChapterEntities(bookId, discovered)
            val sortOrder = runCatching { ChapterSortOrder.valueOf(book.sortOrder) }
                .getOrDefault(ChapterSortOrder.CHAPTER_NUMBER)

            val combined = (existingChapters + parsedNew).map { it.toDomainModel() }
            val sorted = ChapterSorter.sortChapters(combined, sortOrder)

            val newEntitiesToInsert = parsedNew.map { newEntity ->
                val newIdx = sorted.indexOfFirst {
                    it.contentUriString == newEntity.contentUriString &&
                        it.startTimeMs == newEntity.startTimeMs &&
                        it.title == newEntity.title
                }.coerceAtLeast(0)
                newEntity.copy(sortIndex = newIdx)
            }
            dao.insertChapters(newEntitiesToInsert)

            // Re-index all chapters cleanly
            val allStored = dao.getChaptersForBookSync(bookId)
            val resorted = ChapterSorter.sortChapters(allStored.map { it.toDomainModel() }, sortOrder)
            resorted.forEachIndexed { idx, ch ->
                dao.updateChapterSortIndex(ch.id, idx)
            }

            val totalDuration = resorted.sumOf { it.effectiveDurationMs }
            dao.updateBookStats(bookId, totalDuration, resorted.size, null)

            Result.success(parsedNew.size)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateSortOrder(bookId: Long, sortOrder: ChapterSortOrder) = withContext(Dispatchers.IO) {
        val book = dao.getAudiobookByIdSync(bookId) ?: return@withContext
        val chapters = dao.getChaptersForBookSync(bookId).map { it.toDomainModel() }
        val sorted = ChapterSorter.sortChapters(chapters, sortOrder)

        sorted.forEachIndexed { index, chapter ->
            dao.updateChapterSortIndex(chapter.id, index)
        }
        dao.updateSortOrder(bookId, sortOrder.name)

        val currentId = book.currentChapterId
        if (currentId != null) {
            val newIndex = sorted.indexOfFirst { it.id == currentId }
            if (newIndex >= 0 && newIndex != book.currentChapterIndex) {
                dao.updatePlaybackProgress(
                    bookId = bookId,
                    chapterId = currentId,
                    chapterIndex = newIndex,
                    positionMs = book.currentPositionMs,
                    lastPlayedAt = book.lastPlayedAt
                )
            }
        }
    }

    suspend fun updateBookMetadata(bookId: Long, title: String, author: String) = withContext(Dispatchers.IO) {
        dao.updateBookMetadata(
            bookId = bookId,
            title = title.trim().ifBlank { "Unbekanntes Hörbuch" },
            author = author.trim().ifBlank { "Unbekannter Autor" }
        )
    }

    suspend fun saveProgress(
        bookId: Long,
        chapterId: Long,
        chapterIndex: Int,
        positionMs: Long,
        markPreviousCompleted: Boolean = false
    ) = withContext(Dispatchers.IO) {
        dao.updatePlaybackProgress(
            bookId = bookId,
            chapterId = chapterId,
            chapterIndex = chapterIndex.coerceAtLeast(0),
            positionMs = positionMs.coerceAtLeast(0L),
            lastPlayedAt = System.currentTimeMillis()
        )
        if (markPreviousCompleted && chapterIndex > 0) {
            val chapters = dao.getChaptersForBookSync(bookId)
            chapters.getOrNull(chapterIndex - 1)?.let { prev ->
                if (!prev.isCompleted) {
                    dao.setChapterCompleted(prev.id, true)
                }
            }
        }
    }

    suspend fun setPlaybackSpeed(bookId: Long, speed: Float) = withContext(Dispatchers.IO) {
        dao.updatePlaybackSpeed(bookId, speed.coerceIn(0.5f, 3.0f))
    }

    suspend fun toggleChapterCompleted(chapterId: Long, completed: Boolean) = withContext(Dispatchers.IO) {
        dao.setChapterCompleted(chapterId, completed)
    }

    suspend fun deleteAudiobook(bookId: Long) = withContext(Dispatchers.IO) {
        val book = dao.getAudiobookByIdSync(bookId)
        dao.deleteAudiobook(bookId)
        book?.coverUriString?.let { uriStr ->
            runCatching {
                val parsed = uriStr.toUri()
                if (parsed.scheme == "file") {
                    val path = parsed.path
                    if (path != null) {
                        val file = File(path)
                        if (file.exists() && file.parentFile?.name == COVER_DIR) {
                            file.delete()
                        }
                    }
                }
            }
        }
    }

    private fun createOrUpdateBookFromFiles(
        files: List<DiscoveredFile>,
        defaultTitle: String,
        customTitle: String?,
        customAuthor: String?,
        folderUriString: String?
    ): Audiobook? {
        if (files.isEmpty()) return null

        // Check if folder already imported -> append only missing files
        if (folderUriString != null) {
            val existingBook = dao.getAudiobookByFolderUriSync(folderUriString)
            if (existingBook != null) {
                val existingChapters = dao.getChaptersForBookSync(existingBook.id)
                val existingUris = existingChapters.map { it.contentUriString }.toSet()
                val newFiles = files.filter { it.uri.toString() !in existingUris }
                if (newFiles.isNotEmpty()) {
                    val newChapters = buildChapterEntities(existingBook.id, newFiles)
                    val sortOrder = runCatching { ChapterSortOrder.valueOf(existingBook.sortOrder) }
                        .getOrDefault(ChapterSortOrder.CHAPTER_NUMBER)
                    dao.insertChapters(newChapters)
                    val allStored = dao.getChaptersForBookSync(existingBook.id)
                    val sorted = ChapterSorter.sortChapters(allStored.map { it.toDomainModel() }, sortOrder)
                    sorted.forEachIndexed { idx, ch -> dao.updateChapterSortIndex(ch.id, idx) }
                    dao.updateBookStats(
                        existingBook.id,
                        sorted.sumOf { it.effectiveDurationMs },
                        sorted.size,
                        null
                    )
                }
                return dao.getAudiobookByIdSync(existingBook.id)?.toDomainModel()
            }
        }

        // Extract book-level metadata from first file
        val firstMeta = extractFileMetadata(files.first().uri, files.first().displayName)
        val bookTitle = customTitle
            ?: firstMeta.album?.takeIf { it.isNotBlank() }
            ?: defaultTitle
        val bookAuthor = customAuthor
            ?: firstMeta.artist?.takeIf { it.isNotBlank() }
            ?: "Unbekannter Autor"

        val bookId = dao.insertAudiobook(
            AudiobookEntity(
                title = bookTitle,
                author = bookAuthor,
                folderUriString = folderUriString,
                dateAdded = System.currentTimeMillis()
            )
        )

        var coverUriString: String? = null
        for (file in files) {
            val coverBytes = extractEmbeddedArt(file.uri)
            if (coverBytes != null && coverBytes.isNotEmpty()) {
                coverUriString = saveCoverArt(bookId, coverBytes)
                break
            }
        }

        val rawChapters = buildChapterEntities(bookId, files)
        val sortedDomain = ChapterSorter.sortChapters(
            rawChapters.map { it.toDomainModel() },
            ChapterSortOrder.CHAPTER_NUMBER
        )
        val indexedEntities = sortedDomain.mapIndexed { idx, ch ->
            AudiobookChapterEntity(
                audiobookId = bookId,
                title = ch.title,
                fileName = ch.fileName,
                contentUriString = ch.contentUriString,
                chapterNumber = ch.chapterNumber,
                startTimeMs = ch.startTimeMs,
                endTimeMs = ch.endTimeMs,
                durationMs = ch.durationMs,
                isCompleted = false,
                sortIndex = idx
            )
        }

        val insertedIds = dao.insertChapters(indexedEntities)
        val totalDuration = indexedEntities.sumOf {
            if (it.endTimeMs > it.startTimeMs) it.endTimeMs - it.startTimeMs else it.durationMs
        }
        dao.updateBookStats(bookId, totalDuration, indexedEntities.size, coverUriString)

        if (insertedIds.isNotEmpty()) {
            dao.updatePlaybackProgress(
                bookId = bookId,
                chapterId = insertedIds.first(),
                chapterIndex = 0,
                positionMs = 0L,
                lastPlayedAt = 0L
            )
        }

        return dao.getAudiobookByIdSync(bookId)?.toDomainModel()
    }

    private fun buildChapterEntities(
        bookId: Long,
        files: List<DiscoveredFile>
    ): List<AudiobookChapterEntity> {
        val result = mutableListOf<AudiobookChapterEntity>()
        val isSingleFileBook = files.size == 1

        for (file in files) {
            val meta = extractFileMetadata(file.uri, file.displayName)
            val ext = file.displayName.substringAfterLast('.', "").lowercase()

            if (isSingleFileBook && ext in mp4ChapterExtensions) {
                val embeddedChapters = M4bChapterParser.extractChapters(context, file.uri, meta.durationMs)
                if (embeddedChapters.size > 1) {
                    embeddedChapters.forEachIndexed { idx, ch ->
                        result.add(
                            AudiobookChapterEntity(
                                audiobookId = bookId,
                                title = ch.title,
                                fileName = file.displayName,
                                contentUriString = file.uri.toString(),
                                chapterNumber = idx + 1,
                                startTimeMs = ch.startTimeMs,
                                endTimeMs = ch.endTimeMs,
                                durationMs = (ch.endTimeMs - ch.startTimeMs).coerceAtLeast(0L)
                            )
                        )
                    }
                    continue
                }
            }

            val fallbackChapterTitle = meta.title
                ?.takeIf { it.isNotBlank() }
                ?: file.displayName.substringBeforeLast('.').ifBlank { file.displayName }

            val extractedNum = ChapterSorter.extractChapterNumber(
                title = fallbackChapterTitle,
                fileName = file.displayName,
                explicitTrackNumber = meta.trackNumber
            )

            result.add(
                AudiobookChapterEntity(
                    audiobookId = bookId,
                    title = fallbackChapterTitle,
                    fileName = file.displayName,
                    contentUriString = file.uri.toString(),
                    chapterNumber = if (extractedNum == Int.MAX_VALUE) 0 else extractedNum,
                    startTimeMs = 0L,
                    endTimeMs = 0L,
                    durationMs = meta.durationMs
                )
            )
        }

        return result
    }

    private data class ExtractedMeta(
        val title: String?,
        val artist: String?,
        val album: String?,
        val durationMs: Long,
        val trackNumber: Int
    )

    private fun extractFileMetadata(uri: Uri, fileName: String): ExtractedMeta {
        val mmr = MediaMetadataRetriever()
        return try {
            mmr.setDataSource(context, uri)
            val title = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.trim()
            val albumArtist = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)?.trim()
            val artist = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.trim()
                ?: mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_AUTHOR)?.trim()
            val album = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)?.trim()
            val durationMs = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
            val trackRaw = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER)
            val trackNum = trackRaw?.split("/")?.firstOrNull()?.trim()?.toIntOrNull() ?: 0

            ExtractedMeta(
                title = title,
                artist = albumArtist?.takeIf { it.isNotBlank() } ?: artist,
                album = album,
                durationMs = durationMs,
                trackNumber = trackNum
            )
        } catch (_: Exception) {
            ExtractedMeta(
                title = fileName.substringBeforeLast('.'),
                artist = null,
                album = null,
                durationMs = 0L,
                trackNumber = 0
            )
        } finally {
            runCatching { mmr.release() }
        }
    }

    private fun extractEmbeddedArt(uri: Uri): ByteArray? {
        val mmr = MediaMetadataRetriever()
        return try {
            mmr.setDataSource(context, uri)
            mmr.embeddedPicture
        } catch (_: Exception) {
            null
        } finally {
            runCatching { mmr.release() }
        }
    }

    private fun saveCoverArt(bookId: Long, bytes: ByteArray): String? {
        return try {
            val dir = File(context.filesDir, COVER_DIR).apply { if (!exists()) mkdirs() }
            val file = File(dir, "book_${bookId}_${System.currentTimeMillis()}.jpg")
            FileOutputStream(file).use { it.write(bytes) }
            Uri.fromFile(file).toString()
        } catch (_: Exception) {
            null
        }
    }

    private fun collectAudioFilesRecursive(
        treeUri: Uri,
        parentDocId: String,
        out: MutableList<DiscoveredFile>,
        depth: Int
    ) {
        if (depth > 4) return
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val entries = queryChildren(treeUri, childrenUri)
        for (entry in entries) {
            if (entry.isDirectory) {
                collectAudioFilesRecursive(treeUri, entry.documentId, out, depth + 1)
            } else if (isSupportedAudio(entry.displayName, entry.mimeType)) {
                out.add(entry)
            }
        }
    }

    private fun queryChildren(treeUri: Uri, childrenUri: Uri): List<DiscoveredFile> {
        val list = mutableListOf<DiscoveredFile>()
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE
        )
        context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)

            while (cursor.moveToNext()) {
                val docId = if (idCol >= 0) cursor.getString(idCol) ?: continue else continue
                val name = if (nameCol >= 0) cursor.getString(nameCol) ?: docId else docId
                val mime = if (mimeCol >= 0) cursor.getString(mimeCol) ?: "" else ""
                val isDir = mime == DocumentsContract.Document.MIME_TYPE_DIR
                val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                list.add(
                    DiscoveredFile(
                        uri = docUri,
                        documentId = docId,
                        displayName = name,
                        mimeType = mime,
                        isDirectory = isDir
                    )
                )
            }
        }
        return list
    }

    private fun queryDocumentDisplayName(treeUri: Uri, docId: String): String? {
        return try {
            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
            context.contentResolver.query(
                docUri,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun queryUriFileName(uri: Uri): String {
        if (uri.scheme == "content") {
            runCatching {
                context.contentResolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val name = cursor.getString(0)
                        if (!name.isNullOrBlank()) return name
                    }
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "Kapitel"
    }

    private fun isSupportedAudio(fileName: String, mimeType: String): Boolean {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        if (ext in supportedExtensions) return true
        return mimeType.startsWith("audio/", ignoreCase = true)
    }

    private fun takePersistablePermission(uri: Uri) {
        try {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: Exception) {
            // Nicht alle DocumentProvider unterstützen persistable permissions
        }
    }

    private data class DiscoveredFile(
        val uri: Uri,
        val documentId: String,
        val displayName: String,
        val mimeType: String,
        val isDirectory: Boolean
    )

    companion object {
        private const val COVER_DIR = "audiobook_covers"
    }
}
