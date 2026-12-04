package com.synapsemusic.dev2

import com.synapsemusic.dev2.model.MusicFolder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4

@RunWith(JUnit4::class)
class MusicFolderTest {

    @Test
    fun testFolderFilteringMatchesSubdirectories() {
        val selectedFolders = listOf(
            MusicFolder(
                uriString = "content://com.android.externalstorage.documents/tree/primary%3AMusic",
                displayName = "Music",
                resolvedPath = "/storage/emulated/0/Music"
            ),
            MusicFolder(
                uriString = "content://com.android.externalstorage.documents/tree/primary%3ADownload%2FHiRes",
                displayName = "HiRes",
                resolvedPath = "/storage/emulated/0/Download/HiRes"
            )
        )

        val trackPaths = listOf(
            "/storage/emulated/0/Music/Album1/song1.flac",
            "/storage/emulated/0/Music/song2.mp3",
            "/storage/emulated/0/Download/HiRes/dsd_track.dsf",
            "/storage/emulated/0/Download/Other/sound.wav",
            "/storage/emulated/0/DCIM/video_audio.mp4",
            "/storage/emulated/0/Ringtones/ringtone.ogg"
        )

        val filtered = trackPaths.filter { path ->
            selectedFolders.any { folder ->
                val cleanPath = folder.resolvedPath.trimEnd('/')
                path.startsWith(cleanPath, ignoreCase = true)
            }
        }

        assertEquals(3, filtered.size)
        assertTrue(filtered.contains("/storage/emulated/0/Music/Album1/song1.flac"))
        assertTrue(filtered.contains("/storage/emulated/0/Music/song2.mp3"))
        assertTrue(filtered.contains("/storage/emulated/0/Download/HiRes/dsd_track.dsf"))
        assertFalse(filtered.contains("/storage/emulated/0/Download/Other/sound.wav"))
        assertFalse(filtered.contains("/storage/emulated/0/Ringtones/ringtone.ogg"))
    }
}
