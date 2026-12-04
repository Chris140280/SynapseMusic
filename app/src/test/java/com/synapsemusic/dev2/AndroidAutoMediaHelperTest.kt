package com.synapsemusic.dev2

import com.synapsemusic.dev2.player.AndroidAutoMediaHelper
import com.synapsemusic.dev2.player.BrowseContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4

@RunWith(JUnit4::class)
class AndroidAutoMediaHelperTest {

    @Test
    fun testEncodeAndParseContextTrackIdWithoutArg() {
        val encoded = AndroidAutoMediaHelper.encodeContextTrackId(BrowseContext.FAVORITES, 42L)
        assertEquals("ctx:fav:42", encoded)

        val parsed = AndroidAutoMediaHelper.parseContextTrackId(encoded)
        assertEquals(BrowseContext.FAVORITES, parsed?.context)
        assertNull(parsed?.contextArg)
        assertEquals(42L, parsed?.trackId)
        assertEquals(42L, AndroidAutoMediaHelper.extractTrackId(encoded))
    }

    @Test
    fun testEncodeAndParseContextTrackIdWithSpecialChars() {
        val artist = "AC/DC & Friends: Live"
        val encoded = AndroidAutoMediaHelper.encodeContextTrackId(BrowseContext.ARTIST, 987L, artist)
        val parsed = AndroidAutoMediaHelper.parseContextTrackId(encoded)

        assertEquals(BrowseContext.ARTIST, parsed?.context)
        assertEquals(artist, parsed?.contextArg)
        assertEquals(987L, parsed?.trackId)
        assertEquals(987L, AndroidAutoMediaHelper.extractTrackId(encoded))
    }

    @Test
    fun testExtractTrackIdHandlesPlainAndInvalidIds() {
        assertEquals(12345L, AndroidAutoMediaHelper.extractTrackId("12345"))
        assertNull(AndroidAutoMediaHelper.extractTrackId("radio/abc-123"))
        assertNull(AndroidAutoMediaHelper.extractTrackId("root/albums"))
        assertNull(AndroidAutoMediaHelper.extractTrackId(null))
    }

    @Test
    fun testPaginationSlicesSafely() {
        val items = (1..25).toList()

        assertEquals((1..10).toList(), AndroidAutoMediaHelper.paginate(items, page = 0, pageSize = 10))
        assertEquals((11..20).toList(), AndroidAutoMediaHelper.paginate(items, page = 1, pageSize = 10))
        assertEquals((21..25).toList(), AndroidAutoMediaHelper.paginate(items, page = 2, pageSize = 10))
        assertEquals(emptyList<Int>(), AndroidAutoMediaHelper.paginate(items, page = 3, pageSize = 10))
        assertEquals(items, AndroidAutoMediaHelper.paginate(items, page = 0, pageSize = 0))
    }
}
