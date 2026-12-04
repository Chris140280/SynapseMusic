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
                    .addMigrations(MIGRATION_4_5)
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
