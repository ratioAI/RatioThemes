package de.ratio.themes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import javax.xml.parsers.DocumentBuilderFactory

class MiuiBackupTest {

    private val dev = MiuiBackup.Device(3040840, 37, "com.xiaomi.mipicks", listOf("abcd"), "hongkong", "OS4.0.7.0", 1000)
    private var n = 0
    private val built = MiuiBackup.build(
        title = "Ratio Test",
        parts = linkedMapOf("icons" to byteArrayOf(1, 2, 3), "wallpaper" to ByteArray(600) { 7 }),
        mtz = byteArrayOf(9, 9),
        previews = mapOf("preview_cover_0.jpg" to byteArrayOf(5)),
        dev = dev,
        newId = { "00000000-0000-0000-0000-00000000000${n++}" },
    )

    /** Liest das tar hinter dem Textkopf und liefert Pfad -> Inhalt. */
    private fun entries(): Map<String, ByteArray> {
        val b = built.bak
        val head = "MIUI BACKUP\n2\ncom.android.thememanager Themes\n-1\n0\nANDROID BACKUP\n5\n0\nnone\n".toByteArray()
        assertTrue(b.copyOfRange(0, head.size).contentEquals(head))
        var pos = head.size
        val out = linkedMapOf<String, ByteArray>()
        while (pos + 512 <= b.size) {
            val h = b.copyOfRange(pos, pos + 512)
            if (h.all { it == 0.toByte() }) break
            fun str(at: Int, len: Int) = String(h, at, len).trimEnd('\u0000')
            val name = str(0, 100)
            val prefix = str(345, 155)
            val size = str(124, 11).toLong(8).toInt()
            // Prüfsumme
            val stored = str(148, 6).toLong(8)
            val calc = h.mapIndexed { i, v -> if (i in 148 until 156) 32 else v.toInt() and 0xff }.sum().toLong()
            assertEquals("Prüfsumme $name", calc, stored)
            pos += 512
            out[if (prefix.isEmpty()) name else "$prefix/$name"] = b.copyOfRange(pos, pos + size)
            pos += ((size + 511) / 512) * 512
        }
        return out
    }

    @Test
    fun enthaeltManifestMetaInhalteUndMtz() {
        val e = entries()
        val base = "apps/com.android.thememanager/ef/MIUI/theme"
        assertTrue(e.containsKey("apps/com.android.thememanager/_manifest"))
        assertEquals("1\ncom.android.thememanager\n3040840\n37\ncom.xiaomi.mipicks\n0\n1\nabcd\n",
            String(e.getValue("apps/com.android.thememanager/_manifest")))
        assertTrue(e.containsKey("$base/.data/meta/theme/${built.themeId}.mrm"))
        assertTrue(e.keys.any { it.startsWith("$base/.data/content/icons/") && e.getValue(it).contentEquals(byteArrayOf(1, 2, 3)) })
        assertTrue(e.keys.any { it.startsWith("$base/.data/content/wallpaper/") && e.getValue(it).size == 600 })
        assertTrue(e.containsKey("$base/.data/preview/theme/${built.themeId}/preview_cover_0.jpg"))
        assertTrue(e.containsKey("$base/Ratio Test.mtz"))
        val theme = String(e.getValue("$base/.data/meta/theme/${built.themeId}.mrm"))
        assertTrue(theme.contains("\"resourceCode\":\"icons\""))
        assertTrue(theme.contains("\"isBackUpVersion\":true"))
    }

    @Test
    fun descriptIstGueltigesXml() {
        val xml = MiuiBackup.descriptXml(1234, dev, now = 1)
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(ByteArrayInputStream(xml.toByteArray()))
        assertEquals("MIUI-backup", doc.documentElement.tagName)
        assertEquals("com.android.thememanager", doc.getElementsByTagName("packageName").item(0).textContent)
        assertEquals("1234", doc.getElementsByTagName("bakFileSize").item(0).textContent)
    }
}
