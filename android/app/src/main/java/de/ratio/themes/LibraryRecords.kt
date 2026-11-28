package de.ratio.themes

import java.security.MessageDigest
import java.util.UUID

/**
 * Erzeugt Einträge im Format der Bibliothek der Designs-App (HyperOS 4, Designs 3.4.x):
 * meta/<teil>/<id>.mrm (JSON), content/<teil>/<id>.mrc (Rohdaten des Teils),
 * meta/theme/<themeId>.mrm (Gesamt-Theme mit subResources) und preview/theme/<themeId>/.
 * Das Format ist von echten Einträgen auf dem Gerät abgeschaut.
 *
 * Teile-Codes: icons (ZIP), lockstyle (Sperrbildschirm-MAML als ZIP),
 * lockscreen (Sperrbildschirm-Hintergrund JPG), wallpaper (Start-Hintergrund JPG).
 */
object LibraryRecords {

    data class Result(
        val themeId: String,
        val partIds: Map<String, String>,
        /** relativer Pfad unter .data -> Inhalt */
        val files: Map<String, ByteArray>,
    )

    fun build(
        title: String,
        parts: Map<String, ByteArray>,
        previewJpg: ByteArray?,
        now: Long = System.currentTimeMillis(),
        newId: () -> String = { UUID.randomUUID().toString() },
    ): Result {
        val themeId = newId()
        val productId = newId()
        val files = linkedMapOf<String, ByteArray>()
        val partIds = linkedMapOf<String, String>()
        val previewName = "en_US_launcher_0.jpg"

        for ((code, bytes) in parts) {
            val id = newId()
            partIds[code] = id
            files["content/$code/$id.mrc"] = bytes
            files["meta/$code/$id.mrm"] = record(
                localId = id, productId = productId, hash = sha1(bytes), size = bytes.size.toLong(),
                now = now, title = title, previews = emptyList(),
                parents = listOf(themeId to "theme"), subs = emptyList(),
            ).toByteArray(Charsets.UTF_8)
        }
        val total = parts.values.sumOf { it.size.toLong() }
        val themeHash = sha1(parts.values.fold(ByteArray(0)) { acc, b -> acc + sha1(b).toByteArray() })
        files["meta/theme/$themeId.mrm"] = record(
            localId = themeId, productId = productId, hash = themeHash, size = total, now = now, title = title,
            previews = if (previewJpg != null) listOf(previewName) else emptyList(),
            parents = emptyList(), subs = partIds.map { it.value to it.key },
        ).toByteArray(Charsets.UTF_8)
        if (previewJpg != null) files["preview/theme/$themeId/$previewName"] = previewJpg
        return Result(themeId, partIds, files)
    }

    fun sha1(b: ByteArray): String =
        MessageDigest.getInstance("SHA-1").digest(b).joinToString("") { "%02x".format(it) }

    private fun str(s: String?) = if (s == null) "null" else "\"" + s
        .replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + "\""

    private fun localized(v: String) = """{"fallback": ${str(v)}, "en_US": ${str(v)}, "de_DE": ${str(v)}}"""

    private fun refs(list: List<Pair<String, String>>) = list.joinToString(",", "[", "]") { (id, code) ->
        """{"localId": ${str(id)}, "resourceCode": ${str(code)}, "extraMeta": {}, "metaPath": null, "contentPath": null}"""
    }

    private fun record(
        localId: String, productId: String, hash: String, size: Long, now: Long, title: String,
        previews: List<String>, parents: List<Pair<String, String>>, subs: List<Pair<String, String>>,
    ): String {
        val prev = previews.joinToString(",", "[", "]") { str(it) }
        return """
            |{
            |  "localId": ${str(localId)},
            |  "onlineId": null,
            |  "assemblyId": ${str(productId)},
            |  "productId": ${str(productId)},
            |  "hash": ${str(hash)},
            |  "platform": 17,
            |  "size": $size,
            |  "updatedTime": $now,
            |  "version": "1.0",
            |  "authors": ${localized("RatioAI")},
            |  "designers": ${localized("RatioAI")},
            |  "titles": ${localized(title)},
            |  "descriptions": ${localized(title)},
            |  "builtInThumbnails": {"en_US": $prev},
            |  "builtInPreviews": {"en_US": $prev},
            |  "thumbnails": [],
            |  "previews": [],
            |  "parentResources": ${refs(parents)},
            |  "subResources": ${refs(subs)},
            |  "extraMeta": {"ratioThemes": "1"},
            |  "metaPath": null,
            |  "contentPath": null,
            |  "rightsPath": null,
            |  "screenRatio": null,
            |  "fontWeight": null,
            |  "miuiAdapterVersion": 3.2,
            |  "wallpaperStyle": 0,
            |  "subResourceType": null,
            |  "isRearScreenEditable": false,
            |  "isThirdParties": false,
            |  "supportAon": false,
            |  "isRearScreenNeedLogin": false
            |}
            |""".trimMargin()
    }
}
