package de.ratio.themes

import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Baut eine HyperOS-Theme-Datei (.mtz). Eine .mtz ist ein ZIP:
 * - description.xml (Metadaten)
 * - "icons" und "lockscreen" als verschachtelte ZIPs ohne Dateiendung
 * - wallpaper/default_wallpaper.jpg und wallpaper/default_lock_wallpaper.jpg
 * - preview/ (Vorschaubilder für die Designs-App)
 *
 * Reines Kotlin ohne Android-Abhängigkeiten, damit es auf der JVM testbar ist.
 */
object MtzBuilder {

    data class Parts(
        val title: String,
        val author: String = "RatioAI",
        val version: String = "0.1",
        val uiVersion: Int = 15,
        val homeWallpaperJpg: ByteArray,
        val lockWallpaperJpg: ByteArray,
        /** Paketname -> PNG (192 x 192). */
        val icons: Map<String, ByteArray>,
        /** MAML-Inhalt für lockscreen/advance/manifest.xml; null = kein Sperrbildschirm-Teil. */
        val lockscreenManifest: String?,
        val previewJpg: ByteArray,
    )

    fun build(p: Parts): ByteArray {
        val root = linkedMapOf<String, ByteArray>()
        root["description.xml"] = descriptionXml(p).toByteArray(Charsets.UTF_8)
        if (p.icons.isNotEmpty()) {
            root["icons"] = zip(p.icons.mapKeys { "res/drawable-xxhdpi/${it.key}.png" })
        }
        if (p.lockscreenManifest != null) {
            root["lockscreen"] = zip(mapOf("advance/manifest.xml" to p.lockscreenManifest.toByteArray(Charsets.UTF_8)))
        }
        root["wallpaper/default_wallpaper.jpg"] = p.homeWallpaperJpg
        root["wallpaper/default_lock_wallpaper.jpg"] = p.lockWallpaperJpg
        root["preview/preview_cover_0.jpg"] = p.previewJpg
        return zip(root)
    }

    fun descriptionXml(p: Parts): String = """
        |<?xml version="1.0" encoding="UTF-8"?>
        |<MIUI-Theme>
        |    <title>${xml(p.title)}</title>
        |    <designer>${xml(p.author)}</designer>
        |    <author>${xml(p.author)}</author>
        |    <version>${xml(p.version)}</version>
        |    <uiVersion>${p.uiVersion}</uiVersion>
        |    <description>${xml(p.title)}</description>
        |</MIUI-Theme>
        |""".trimMargin()

    /** Einfacher Sperrbildschirm: Hintergrund, große Uhr, Datum, Hinweistext. */
    fun testLockscreen(label: String): String = """
        |<?xml version="1.0" encoding="utf-8"?>
        |<Lockscreen version="1" frameRate="30" screenWidth="1080" displayDesktop="false">
        |    <Wallpaper/>
        |    <DateTime x="#screen_width/2" y="260" align="center" size="220" bold="true" color="#ffffffff" format="HH:mm"/>
        |    <DateTime x="#screen_width/2" y="540" align="center" size="48" color="#ffffffff" format="EEEE, d. MMMM"/>
        |    <Text x="#screen_width/2" y="640" align="center" size="40" bold="true" color="#ffffd400" text="${xml(label)}"/>
        |    <Text x="#screen_width/2" y="#screen_height-140" align="center" size="34" color="#ccffffff" text="Nach oben wischen"/>
        |    <Unlocker name="unlocker">
        |        <StartPoint x="0" y="1700" w="1080" h="700"/>
        |        <EndPoint x="0" y="0" w="1080" h="1300"/>
        |    </Unlocker>
        |</Lockscreen>
        |""".trimMargin()

    fun zip(entries: Map<String, ByteArray>): ByteArray {
        val bos = ByteArrayOutputStream()
        ZipOutputStream(bos).use { z ->
            for ((name, data) in entries) {
                z.putNextEntry(ZipEntry(name))
                z.write(data)
                z.closeEntry()
            }
        }
        return bos.toByteArray()
    }

    private fun xml(s: String) = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
}
