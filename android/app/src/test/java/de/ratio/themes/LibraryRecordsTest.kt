package de.ratio.themes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryRecordsTest {

    private var n = 0
    private val r = LibraryRecords.build(
        title = "Test \"5\"",
        parts = linkedMapOf("icons" to byteArrayOf(1, 2), "wallpaper" to byteArrayOf(3)),
        previewJpg = byteArrayOf(9),
        now = 1000L,
        newId = { "id-${n++}" },
    )

    @Test
    fun legtAlleDateienAn() {
        assertEquals("id-0", r.themeId)
        assertEquals(
            setOf(
                "content/icons/id-2.mrc", "meta/icons/id-2.mrm",
                "content/wallpaper/id-3.mrc", "meta/wallpaper/id-3.mrm",
                "meta/theme/id-0.mrm", "preview/theme/id-0/en_US_launcher_0.jpg",
            ),
            r.files.keys
        )
    }

    @Test
    fun themeVerweistAufTeileUndTeileAufTheme() {
        val theme = String(r.files.getValue("meta/theme/id-0.mrm"))
        assertTrue(theme.contains("\"localId\": \"id-2\", \"resourceCode\": \"icons\""))
        assertTrue(theme.contains("\"localId\": \"id-3\", \"resourceCode\": \"wallpaper\""))
        assertTrue(theme.contains("Test \\\"5\\\""))
        val icons = String(r.files.getValue("meta/icons/id-2.mrm"))
        assertTrue(icons.contains("\"parentResources\": [{\"localId\": \"id-0\", \"resourceCode\": \"theme\""))
        assertTrue(icons.contains("\"hash\": \"${LibraryRecords.sha1(byteArrayOf(1, 2))}\""))
        assertTrue(icons.contains("\"size\": 2,"))
        assertTrue(icons.contains("\"ratioThemes\""))
    }

    @Test
    fun sha1Stimmt() {
        assertEquals("a9993e364706816aba3e25717850c26c9cd0d89d", LibraryRecords.sha1("abc".toByteArray()))
    }
}
