package com.synapsemusic.dev2.model

enum class ChapterSortOrder(val label: String) {
    CHAPTER_NUMBER("Kapitel (Standard)"),
    TITLE_ASC("Titel (A–Z)"),
    TITLE_DESC("Titel (Z–A)"),
    FILENAME_ASC("Dateiname (A–Z)"),
    REVERSE("Umgekehrt")
}

data class Audiobook(
    val id: Long,
    val title: String,
    val author: String,
    val coverUriString: String? = null,
    val folderUriString: String? = null,
    val sortOrder: ChapterSortOrder = ChapterSortOrder.CHAPTER_NUMBER,
    val currentChapterId: Long? = null,
    val currentChapterIndex: Int = 0,
    val currentPositionMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val totalDurationMs: Long = 0L,
    val chapterCount: Int = 0,
    val lastPlayedAt: Long = 0L,
    val dateAdded: Long = System.currentTimeMillis()
)

data class AudiobookChapter(
    val id: Long,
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
    val isSingleFileSlice: Boolean
        get() = endTimeMs > startTimeMs

    val effectiveDurationMs: Long
        get() = if (isSingleFileSlice) (endTimeMs - startTimeMs).coerceAtLeast(0L) else durationMs.coerceAtLeast(0L)
}

object ChapterSorter {

    private val numberRegex = Regex("(\\d+)")
    private val chapterPrefixRegex = Regex(
        "(?:kapitel|chapter|chap|kap|teil|part|folge|episode|cd|disc|track|tr)[\\s._-]*(\\d+)",
        RegexOption.IGNORE_CASE
    )

    fun extractChapterNumber(title: String, fileName: String, explicitTrackNumber: Int = 0): Int {
        if (explicitTrackNumber > 0) return explicitTrackNumber

        chapterPrefixRegex.find(title)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { return it }
        chapterPrefixRegex.find(fileName)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { return it }

        val cleanFileName = fileName.substringBeforeLast('.')
        val leadingNum = Regex("^\\s*(\\d+)").find(cleanFileName)?.groupValues?.getOrNull(1)?.toIntOrNull()
        if (leadingNum != null) return leadingNum

        val titleLeadingNum = Regex("^\\s*(\\d+)").find(title)?.groupValues?.getOrNull(1)?.toIntOrNull()
        if (titleLeadingNum != null) return titleLeadingNum

        return numberRegex.find(cleanFileName)?.groupValues?.getOrNull(1)?.toIntOrNull()
            ?: numberRegex.find(title)?.groupValues?.getOrNull(1)?.toIntOrNull()
            ?: Int.MAX_VALUE
    }

    fun sortChapters(
        chapters: List<AudiobookChapter>,
        sortOrder: ChapterSortOrder
    ): List<AudiobookChapter> {
        return when (sortOrder) {
            ChapterSortOrder.CHAPTER_NUMBER -> {
                chapters.sortedWith(
                    compareBy<AudiobookChapter>(
                        { if (it.chapterNumber > 0) it.chapterNumber else Int.MAX_VALUE },
                        { extractChapterNumber(it.title, it.fileName, it.chapterNumber) }
                    ).thenComparator { a, b ->
                        compareNatural(a.fileName.ifBlank { a.title }, b.fileName.ifBlank { b.title })
                    }.thenBy { it.startTimeMs }
                )
            }
            ChapterSortOrder.TITLE_ASC -> {
                chapters.sortedWith { a, b -> compareNatural(a.title, b.title) }
            }
            ChapterSortOrder.TITLE_DESC -> {
                chapters.sortedWith { a, b -> compareNatural(b.title, a.title) }
            }
            ChapterSortOrder.FILENAME_ASC -> {
                chapters.sortedWith { a, b ->
                    compareNatural(a.fileName.ifBlank { a.title }, b.fileName.ifBlank { b.title })
                }
            }
            ChapterSortOrder.REVERSE -> {
                sortChapters(chapters, ChapterSortOrder.CHAPTER_NUMBER).reversed()
            }
        }
    }

    fun compareNatural(a: String, b: String): Int {
        val tokensA = tokenizeNatural(a.lowercase())
        val tokensB = tokenizeNatural(b.lowercase())
        val count = minOf(tokensA.size, tokensB.size)

        for (i in 0 until count) {
            val ta = tokensA[i]
            val tb = tokensB[i]
            if (ta == tb) continue

            val numA = ta.toBigIntegerOrNull()
            val numB = tb.toBigIntegerOrNull()
            val cmp = if (numA != null && numB != null) {
                numA.compareTo(numB)
            } else {
                ta.compareTo(tb)
            }
            if (cmp != 0) return cmp
        }
        return tokensA.size.compareTo(tokensB.size)
    }

    private fun tokenizeNatural(input: String): List<String> {
        val tokens = mutableListOf<String>()
        var lastEnd = 0
        for (match in numberRegex.findAll(input)) {
            if (match.range.first > lastEnd) {
                tokens.add(input.substring(lastEnd, match.range.first))
            }
            tokens.add(match.value)
            lastEnd = match.range.last + 1
        }
        if (lastEnd < input.length) {
            tokens.add(input.substring(lastEnd))
        }
        return tokens
    }

    fun calculateProgress(
        chapters: List<AudiobookChapter>,
        currentChapterIndex: Int,
        currentPositionMs: Long
    ): Pair<Long, Long> {
        if (chapters.isEmpty()) return 0L to 0L
        val total = chapters.sumOf { it.effectiveDurationMs }
        if (total <= 0L) return 0L to 0L

        val safeIndex = currentChapterIndex.coerceIn(0, chapters.lastIndex)
        val currentChapter = chapters[safeIndex]
        val elapsed = if (currentChapter.isSingleFileSlice) {
            currentPositionMs.coerceIn(0L, total)
        } else {
            val beforeMs = chapters.take(safeIndex).sumOf { it.effectiveDurationMs }
            val inChapter = currentPositionMs.coerceIn(0L, currentChapter.effectiveDurationMs)
            (beforeMs + inChapter).coerceIn(0L, total)
        }
        return elapsed to total
    }
}
