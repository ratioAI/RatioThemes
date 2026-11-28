package de.ratio.themes

import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.util.UUID

/**
 * Baut ein Backup der Designs-App im Format von Xiaomis Backup-App („MIUI BACKUP“ v2).
 * Die Backup-App (System-App) stellt es wieder her und legt das Theme damit regulär
 * im Katalog der Designs-App an – ohne Root.
 *
 * Aufbau: Textkopf, darauf ein unkomprimiertes Android-Backup (tar) mit
 * apps/<paket>/_manifest und den Bibliotheksdateien unter apps/<paket>/ef/MIUI/theme/.
 * Ordner im Speicher: /sdcard/MIUI/backup/AllBackup/<yyyyMMdd_HHmmss>/ mit
 * "Themes(com.android.thememanager).bak" und "descript.xml".
 */
object MiuiBackup {

    const val PKG = "com.android.thememanager"
    const val BAK_NAME = "Themes(com.android.thememanager).bak"
    const val MARKER = "ratiothemes"

    data class Device(val versionCode: Long, val sdk: Int, val installer: String, val signatures: List<String>,
                      val deviceName: String, val osVersion: String, val storageLeft: Long)

    data class Built(val bak: ByteArray, val themeId: String)

    /** parts: Teil-Code (icons, lockstyle, wallpaper, lockscreen) -> Rohdaten. */
    fun build(title: String, parts: Map<String, ByteArray>, mtz: ByteArray, previews: Map<String, ByteArray>,
              dev: Device, newId: () -> String = { UUID.randomUUID().toString() }): Built {
        val themeId = newId()
        val assembly = newId()
        val base = "apps/$PKG/ef/MIUI/theme"
        val out = ByteArrayOutputStream()
        out.write("MIUI BACKUP\n2\n$PKG Themes\n-1\n0\nANDROID BACKUP\n5\n0\nnone\n".toByteArray())
        val tar = Tar(out)
        tar.file("apps/$PKG/_manifest", buildString {
            append("1\n$PKG\n${dev.versionCode}\n${dev.sdk}\n${dev.installer}\n0\n${dev.signatures.size}\n")
            dev.signatures.forEach { append(it).append('\n') }
        }.toByteArray())

        val ids = parts.keys.associateWith { newId() }
        tar.file("$base/.data/meta/theme/$themeId.mrm",
            meta(themeId, assembly, "theme", LibraryRecords.sha1(mtz), mtz.size.toLong(), title, null, ids.map { it.value to it.key }))
        tar.file("$base/.data/content/theme/$themeId.mrc", ByteArray(0))
        for ((code, bytes) in parts) {
            val id = ids.getValue(code)
            tar.file("$base/.data/meta/$code/$id.mrm", meta(id, assembly, code, LibraryRecords.sha1(bytes), bytes.size.toLong(), title, themeId, emptyList()))
            tar.file("$base/.data/content/$code/$id.mrc", bytes)
        }
        for ((name, bytes) in previews) tar.file("$base/.data/preview/theme/$themeId/$name", bytes)
        tar.file("$base/${title.replace(Regex("[^A-Za-z0-9 _-]"), "_")}.mtz", mtz)
        out.write(ByteArray(1024))
        return Built(out.toByteArray(), themeId)
    }

    fun descriptXml(bakSize: Long, dev: Device, now: Long = System.currentTimeMillis()): String = buildString {
        append("<?xml version='1.0' encoding='UTF-8' standalone='yes' ?>")
        append("<!-- $MARKER -->")
        append("<MIUI-backup><jsonMsg></jsonMsg><bakVersion>2</bakVersion><brState>3</brState><autoBackup>false</autoBackup>")
        append("<device>${x(dev.deviceName)}</device><miuiVersion>${x(dev.osVersion)}</miuiVersion><date>$now</date>")
        append("<size>$bakSize</size><storageLeft>${dev.storageLeft}</storageLeft><supportReconnect>true</supportReconnect>")
        append("<autoRetransferCnt>0</autoRetransferCnt><transRealCompletedSize>0</transRealCompletedSize>")
        append("<packages><package><packageName>$PKG</packageName><feature>-1</feature><bakFile>${x(BAK_NAME)}</bakFile>")
        append("<bakType>1</bakType><pkgSize>$bakSize</pkgSize><sdSize>0</sdSize><state>1</state><completedSize>$bakSize</completedSize>")
        append("<error>0</error><progType>0</progType><bakFileSize>$bakSize</bakFileSize><transingCompletedSize>0</transingCompletedSize>")
        append("<transingTotalSize>$bakSize</transingTotalSize><transingSdCompletedSize>0</transingSdCompletedSize>")
        append("<sectionSize>0</sectionSize><sendingIndex>0</sendingIndex></package></packages><filesModifyTime /></MIUI-backup>")
    }

    private fun x(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    private fun j(s: String?) = if (s == null) "null" else "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + "\""

    private fun meta(id: String, assembly: String, code: String, hash: String, size: Long, title: String,
                     parent: String?, children: List<Pair<String, String>>): ByteArray = buildString {
        append("{\"localId\":${j(id)},\"onlineId\":null,\"assemblyId\":${j(assembly)},\"productId\":null,")
        append("\"hash\":${j(hash)},\"platform\":17,\"size\":$size,\"updatedTime\":0,\"version\":\"1.0\",")
        append("\"authors\":{\"fallback\":\"RatioAI\"},\"designers\":{\"fallback\":\"RatioAI\"},")
        append("\"titles\":{\"fallback\":${j(title)}},\"descriptions\":{\"fallback\":${j(title)}},")
        append("\"builtInThumbnails\":{\"fallback\":[]},\"builtInPreviews\":{\"fallback\":[]},\"thumbnails\":[],\"previews\":[],")
        append("\"parentResources\":[")
        if (parent != null) append("{\"localId\":${j(parent)},\"resourceCode\":\"theme\",\"extraMeta\":{}}")
        append("],\"subResources\":[")
        append(children.joinToString(",") { (cid, c) -> "{\"localId\":${j(cid)},\"resourceCode\":${j(c)},\"extraMeta\":{}}" })
        append("],\"extraMeta\":{\"ratioThemes\":\"1\"},\"resourceCode\":${j(code)},\"price\":0,\"isBackUpVersion\":true,\"themeType\":0,\"miuiAdapterVersion\":\"3.3\"}")
    }.toByteArray()

    /** Minimaler ustar-Schreiber (lange Pfade über das prefix-Feld). */
    class Tar(private val out: OutputStream) {
        fun file(path: String, data: ByteArray) {
            out.write(header(path, data.size.toLong()))
            out.write(data)
            val r = data.size % 512
            if (r > 0) out.write(ByteArray(512 - r))
        }

        fun header(path: String, size: Long): ByteArray {
            val h = ByteArray(512)
            val (prefix, name) = split(path)
            name.toByteArray().copyInto(h, 0)
            octal(h, 100, 8, 420)          // Modus 0644
            octal(h, 108, 8, 1000)         // uid
            octal(h, 116, 8, 1000)         // gid
            octal(h, 124, 12, size)
            octal(h, 136, 12, 1700000000)  // feste Zeit, damit Tests reproduzierbar sind
            h[156] = '0'.code.toByte()
            "ustar\u0000".toByteArray().copyInto(h, 257)
            "00".toByteArray().copyInto(h, 263)
            prefix.toByteArray().copyInto(h, 345)
            for (i in 148 until 156) h[i] = 32
            val sum = h.sumOf { it.toInt() and 0xff }.toLong()
            octal(h, 148, 7, sum)
            h[155] = 32
            return h
        }

        private fun split(path: String): Pair<String, String> {
            if (path.toByteArray().size <= 100) return "" to path
            for (i in path.indices.reversed()) {
                if (path[i] != '/') continue
                val pre = path.substring(0, i)
                val name = path.substring(i + 1)
                if (pre.toByteArray().size <= 155 && name.toByteArray().size <= 100) return pre to name
            }
            error("Pfad zu lang für tar: $path")
        }

        private fun octal(h: ByteArray, at: Int, len: Int, v: Long) {
            v.toString(8).padStart(len - 1, '0').takeLast(len - 1).toByteArray().copyInto(h, at)
            h[at + len - 1] = 0
        }
    }
}
