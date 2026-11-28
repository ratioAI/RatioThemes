package de.ratio.themes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

class MtzBuilderTest {

    private fun entries(bytes: ByteArray): Map<String, ByteArray> {
        val out = linkedMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                out[e.name] = z.readBytes()
            }
        }
        return out
    }

    private val parts = MtzBuilder.Parts(
        title = "Test & <Theme>",
        homeWallpaperJpg = byteArrayOf(1),
        lockWallpaperJpg = byteArrayOf(2),
        icons = mapOf("com.android.settings" to byteArrayOf(3)),
        lockscreenManifest = MtzBuilder.testLockscreen("A \"B\""),
        previewJpg = byteArrayOf(4),
    )

    @Test
    fun hatAlleTeileAnDerRichtigenStelle() {
        val e = entries(MtzBuilder.build(parts))
        assertEquals(
            listOf("description.xml", "icons", "lockscreen", "wallpaper/default_wallpaper.jpg",
                "wallpaper/default_lock_wallpaper.jpg", "preview/preview_cover_0.jpg"),
            e.keys.toList()
        )
        val icons = entries(e.getValue("icons"))
        assertEquals(listOf("res/drawable-xxhdpi/com.android.settings.png"), icons.keys.toList())
        val lock = entries(e.getValue("lockscreen"))
        assertTrue(lock.containsKey("advance/manifest.xml"))
    }

    @Test
    fun xmlIstGueltigUndEscaped() {
        val e = entries(MtzBuilder.build(parts))
        val f = DocumentBuilderFactory.newInstance()
        val desc = f.newDocumentBuilder().parse(ByteArrayInputStream(e.getValue("description.xml")))
        assertEquals("MIUI-Theme", desc.documentElement.tagName)
        assertEquals("Test & <Theme>", desc.getElementsByTagName("title").item(0).textContent)
        val lock = entries(e.getValue("lockscreen")).getValue("advance/manifest.xml")
        val doc = f.newDocumentBuilder().parse(ByteArrayInputStream(lock))
        assertEquals("Lockscreen", doc.documentElement.tagName)
    }

    @Test
    fun ohneIconsUndSperrbildschirmFehlenDieseTeile() {
        val e = entries(MtzBuilder.build(parts.copy(icons = emptyMap(), lockscreenManifest = null)))
        assertTrue("icons" !in e)
        assertTrue("lockscreen" !in e)
    }
}
