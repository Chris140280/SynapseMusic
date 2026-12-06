package com.synapsemusic.dev2.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        TrackEntity::class,
        RadioStationEntity::class,
        AudiobookEntity::class,
        AudiobookChapterEntity::class
    ],
    version = 5,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun trackDao(): TrackDao
    abstract fun radioStationDao(): RadioStationDao
    abstract fun audiobookDao(): AudiobookDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        private fun ensureV4Schema(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `tracks` (
                    `id` INTEGER NOT NULL,
                    `title` TEXT NOT NULL,
                    `artist` TEXT NOT NULL,
                    `album` TEXT NOT NULL,
                    `albumId` INTEGER NOT NULL,
                    `durationMs` INTEGER NOT NULL,
                    `contentUriString` TEXT NOT NULL,
                    `albumArtUriString` TEXT,
                    `path` TEXT NOT NULL,
                    `sizeBytes` INTEGER NOT NULL,
                    `mimeType` TEXT NOT NULL,
                    `format` TEXT NOT NULL,
                    `sampleRate` INTEGER NOT NULL,
                    `bitDepth` INTEGER NOT NULL,
                    `bitrateKbps` INTEGER NOT NULL,
                    `isLossless` INTEGER NOT NULL,
                    `isFavorite` INTEGER NOT NULL,
                    `playCount` INTEGER NOT NULL,
                    `dateAdded` INTEGER NOT NULL,
                    `genre` TEXT NOT NULL,
                    `trackNumber` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )

            val existingColumns = mutableSetOf<String>()
            db.query("PRAGMA table_info(`tracks`)").use { cursor ->
                val nameIdx = cursor.getColumnIndex("name")
                while (cursor.moveToNext()) {
                    if (nameIdx >= 0) {
                        existingColumns.add(cursor.getString(nameIdx))
                    }
                }
            }
            if ("genre" !in existingColumns) {
                db.execSQL("ALTER TABLE `tracks` ADD COLUMN `genre` TEXT NOT NULL DEFAULT 'Unbekannt'")
            }
            if ("trackNumber" !in existingColumns) {
                db.execSQL("ALTER TABLE `tracks` ADD COLUMN `trackNumber` INTEGER NOT NULL DEFAULT 0")
            }

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `favorite_radio_stations` (
                    `stationuuid` TEXT NOT NULL,
                    `name` TEXT NOT NULL,
                    `url` TEXT NOT NULL,
                    `favicon` TEXT,
                    `tags` TEXT NOT NULL,
                    `country` TEXT NOT NULL,
                    `codec` TEXT NOT NULL,
                    `bitrate` INTEGER NOT NULL,
                    `votes` INTEGER NOT NULL,
                    `addedTimestamp` INTEGER NOT NULL,
                    PRIMARY KEY(`stationuuid`)
                )
                """.trimIndent()
            )
        }

        val MIGRATION_1_4 = object : Migration(1, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureV4Schema(db)
            }
        }

        val MIGRATION_2_4 = object : Migration(2, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureV4Schema(db)
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureV4Schema(db)
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `audiobooks` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `title` TEXT NOT NULL,
                        `author` TEXT NOT NULL,
                        `coverUriString` TEXT,
                        `folderUriString` TEXT,
                        `sortOrder` TEXT NOT NULL,
                        `currentChapterId` INTEGER,
                        `currentChapterIndex` INTEGER NOT NULL,
                        `currentPositionMs` INTEGER NOT NULL,
                        `playbackSpeed` REAL NOT NULL,
                        `totalDurationMs` INTEGER NOT NULL,
                        `chapterCount` INTEGER NOT NULL,
                        `lastPlayedAt` INTEGER NOT NULL,
                        `dateAdded` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `audiobook_chapters` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `audiobookId` INTEGER NOT NULL,
                        `title` TEXT NOT NULL,
                        `fileName` TEXT NOT NULL,
                        `contentUriString` TEXT NOT NULL,
                        `chapterNumber` INTEGER NOT NULL,
                        `startTimeMs` INTEGER NOT NULL,
                        `endTimeMs` INTEGER NOT NULL,
                        `durationMs` INTEGER NOT NULL,
                        `isCompleted` INTEGER NOT NULL,
                        `sortIndex` INTEGER NOT NULL,
                        FOREIGN KEY(`audiobookId`) REFERENCES `audiobooks`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_audiobook_chapters_audiobookId` ON `audiobook_chapters` (`audiobookId`)"
                )
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "synapse_music.db"
                )
                    .addMigrations(
                        MIGRATION_1_4,
                        MIGRATION_2_4,
                        MIGRATION_3_4,
                        MIGRATION_4_5
                    )
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
