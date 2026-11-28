package de.ratio.themes

import android.app.WallpaperManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import androidx.core.content.FileProvider
import java.io.File

/**
 * Meilenstein 0: prüft auf dem echten Gerät, welche Wege zum Anwenden von Themes funktionieren.
 * Alles wird ins Protokoll geschrieben, damit es ausgewertet werden kann.
 */
class Probe(private val ctx: Context, private val log: (String) -> Unit) {

    private val tm = "com.android.thememanager"
    private val tmData = "/sdcard/Android/data/$tm/files/MIUI/theme/.data"
    private val editorActivity = "$tm/$tm.ApplyThemeForScreenshot"
    private val shared = "/sdcard/Download/RatioThemes"

    private fun sh(label: String, cmd: String, maxChars: Int = 3000): Shell.Result {
        val r = Shell.run(cmd)
        val body = r.text().ifBlank { "(leer)" }.let { if (it.length > maxChars) it.take(maxChars) + "\n… (gekürzt)" else it }
        log("\$ $label [exit ${r.code}]\n$body")
        return r
    }

    // ---------------------------------------------------------------- Diagnose
    fun diagnose() {
        log("== Diagnose ==")
        log("Gerät: ${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE}), Android ${Build.VERSION.RELEASE} / API ${Build.VERSION.SDK_INT}")
        log("Shizuku läuft: ${Shell.running()}, Berechtigung: ${Shell.granted()}, UID: ${Shell.uid()}")
        if (!Shell.granted()) {
            log("Ohne Shizuku nur Stufe 1 möglich.")
            return
        }
        sh("HyperOS", "getprop ro.mi.os.version.name; getprop ro.mi.os.version.incremental; getprop ro.product.mod_device; getprop ro.miui.region")
        sh("Designs-App Version", "dumpsys package $tm | grep -m 4 -E 'versionName|versionCode|lastUpdateTime'")
        sh("support3.0-Marker", "dumpsys package $tm | grep -c 'com.android.thememanager.support3.0'")
        sh("Editor-Einstieg", "cmd package resolve-activity --components -n $editorActivity 2>&1 | head -5")
        sh("AOD-Paket", "pm list packages com.miui.aod")
        sh("Bibliothek", "ls -la $tmData 2>&1; ls $tmData/meta 2>&1")
        sh("Theme-Einträge (meta/theme)", "ls -la $tmData/meta/theme 2>&1 | head -20")
        sh("Beispiel-Eintrag (.mrm)", "f=\$(ls $tmData/meta/theme/*.mrm 2>/dev/null | head -1); echo \$f; [ -n \"\$f\" ] && head -c 3500 \"\$f\"")
        sh("Inhalte (content)", "ls $tmData/content 2>&1; ls $tmData/content/* 2>&1 | head -30")
        sh("Import-Ordner", "ls -laR $tmData/import 2>&1 | head -30")
        sh("Lizenzen", "ls $tmData/rights/theme 2>&1 | head -10; ls $tmData/rights/theme 2>/dev/null | wc -l")
        sh("Aktives Theme", "ls -la /data/system/theme 2>&1 | head -30; stat -c 'geändert: %y' /data/system/theme 2>&1")
        sh("Icon-Cache", "ls -la /data/system/theme_magic 2>&1 | head; ls /data/system/theme_magic/customized_icons 2>&1 | head -5")
        sh("Schreibtest Bibliothek", "touch $tmData/.ratio_test && echo schreibbar && rm $tmData/.ratio_test")
        log("== Diagnose fertig ==")
    }

    // ---------------------------------------------------------------- Stufe 1
    fun stage1Wallpaper() {
        log("== Stufe 1: Hintergrund über WallpaperManager ==")
        try {
            val wm = WallpaperManager.getInstance(ctx)
            val home = TestImages.wallpaper(Color.rgb(0, 140, 255), Color.rgb(120, 40, 220), "Stufe 1 · Start")
            val lock = TestImages.wallpaper(Color.rgb(255, 90, 120), Color.rgb(255, 170, 40), "Stufe 1 · Sperre")
            wm.setBitmap(home, null, true, WallpaperManager.FLAG_SYSTEM)
            wm.setBitmap(lock, null, true, WallpaperManager.FLAG_LOCK)
            log("OK: Start- und Sperrbildschirm-Hintergrund gesetzt. Bitte auf dem Handy nachsehen.")
        } catch (t: Throwable) {
            log("FEHLER: ${t.javaClass.simpleName}: ${t.message}")
        }
    }

    // ---------------------------------------------------------------- Test-Theme bauen
    fun buildTestTheme(): File {
        val icons = TestImages.TEST_ICON_APPS.mapValues { TestImages.png(TestImages.icon(it.value)) }
        val home = TestImages.jpg(TestImages.wallpaper(Color.rgb(20, 160, 90), Color.rgb(10, 60, 120), "Stufe 2 · Start"))
        val lock = TestImages.jpg(TestImages.wallpaper(Color.rgb(20, 20, 30), Color.rgb(20, 160, 90), "Stufe 2 · Sperre"))
        val bytes = MtzBuilder.build(
            MtzBuilder.Parts(
                title = "RatioThemes Test",
                homeWallpaperJpg = home,
                lockWallpaperJpg = lock,
                icons = icons,
                lockscreenManifest = MtzBuilder.testLockscreen("RATIOTHEMES TEST"),
                previewJpg = home,
            )
        )
        val dir = ctx.getExternalFilesDir(null) ?: ctx.filesDir
        val f = File(dir, "RatioTest.mtz")
        f.writeBytes(bytes)
        log("Test-Theme gebaut: ${f.absolutePath} (${bytes.size / 1024} KB, ${icons.size} gelbe Icons, Sperrbildschirm mit Text „RATIOTHEMES TEST“)")
        return f
    }

    private fun themeStamp(): String = Shell.run("stat -c %Y /data/system/theme 2>&1").text()

    // ---------------------------------------------------------------- Stufe 2 + 3
    fun stage2FullTheme() {
        log("== Stufe 2/3: volles Test-Theme ==")
        val f = buildTestTheme()
        if (!Shell.granted()) {
            log("Shizuku fehlt: Theme liegt nur in der App. Abbruch.")
            return
        }
        val before = themeStamp()
        log("Zeitstempel aktives Theme vorher: $before")
        sh("In Downloads kopieren", "mkdir -p $shared && cp '${f.absolutePath}' $shared/RatioTest.mtz && ls -la $shared")

        val editor = Shell.run("cmd package resolve-activity --components -n $editorActivity 2>&1").text()
        val hasEditor = editor.contains("ApplyThemeForScreenshot") && !editor.contains("No activity", ignoreCase = true)
        if (hasEditor) {
            val v3 = Shell.run("dumpsys package $tm | grep -c 'com.android.thememanager.support3.0'").out.trim().toIntOrNull() ?: 0
            log("Editor-Einstieg vorhanden (support3.0: ${v3 > 0}). Wende an wie Xiaomis Theme-Editor …")
            if (v3 > 0) {
                val target = "/sdcard/Android/data/$tm/files/temp.mtz"
                sh("Schritt init", "rm -f /sdcard/Download/auto/temp.mtz; am start -n $editorActivity -e api_called_from ThemeEditor -e ver2_step ver2_step_init")
                Thread.sleep(1500)
                sh("Kopieren", "cp '${f.absolutePath}' $target && ls -la $target")
                sh("Schritt apply", "am start -n $editorActivity -e api_called_from ThemeEditor -e ver2_step ver2_step_apply -e theme_file_path $target")
            } else {
                sh("Kopieren", "cp '${f.absolutePath}' /sdcard/temp.mtz")
                sh("Anwenden", "am start -n $editorActivity -e api_called_from ThemeEditor -e theme_file_path /sdcard/temp.mtz")
            }
        } else {
            log("Kein Editor-Einstieg (typisch für globale Firmware). Versuche, die .mtz der Designs-App zu übergeben …")
            openInThemeManager(f)
        }

        log("Warte 10 Sekunden …")
        Thread.sleep(10_000)
        val after = themeStamp()
        log("Zeitstempel aktives Theme nachher: $after → ${if (after != before) "GEÄNDERT (Theme wurde angewendet)" else "unverändert"}")
        sh("Aktives Theme jetzt", "ls -la /data/system/theme 2>&1 | head -30")
        log("Bitte prüfen: Grüner Hintergrund? Gelbe Icons (Einstellungen, Kamera, Galerie …)? Sperrbildschirm mit „RATIOTHEMES TEST“?")
    }

    private fun openInThemeManager(f: File) {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
        val i = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/octet-stream")
            setPackage(tm)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            ctx.startActivity(i)
            log("Designs-App hat die Datei angenommen (Ansicht geöffnet). Wenn dort „Anwenden“ erscheint: bitte tippen.")
        } catch (e: ActivityNotFoundException) {
            log("Designs-App nimmt .mtz nicht direkt an. Datei liegt unter Download/RatioThemes/RatioTest.mtz für einen Import von Hand.")
        } catch (t: Throwable) {
            log("Öffnen fehlgeschlagen: ${t.javaClass.simpleName}: ${t.message}")
        }
    }

    // ---------------------------------------------------------------- Stufe 3: Lizenz und Icons prüfen
    fun stage3Check() {
        log("== Stufe 3: Icons und Lizenzprüfung ==")
        if (!Shell.granted()) { log("Shizuku fehlt."); return }
        sh("Icons im aktiven Theme", "ls -la /data/system/theme/icons 2>&1; ls /data/system/theme_magic/customized_icons 2>&1 | head -10")
        sh("Systemprotokoll (Lizenz/Theme)", "logcat -d 2>/dev/null | grep -v SDM | grep -i -E 'thememanager|ThemeReceiver|DrmManager|isLegal|downloadRight|rights file|CHECK_TIME' | tail -60", 6000)
        sh("Zeitstempel", "stat -c 'geändert: %y' /data/system/theme 2>&1")
        log("Wichtig: Sind die gelben Test-Icons auf dem Startbildschirm zu sehen? Bitte im Protokoll mit Ja/Nein antworten.")
    }

    // ---------------------------------------------------------------- Test 6: Icons über den ThemeService
    fun stage6IconService() {
        log("== Test 6: einzelne Icons über den ThemeService der Designs-App ==")
        val apps = listOf("com.android.settings", "com.android.camera", "com.miui.gallery", "com.android.deskclock")
        val icons = apps.associateWith { TestImages.icon(TestImages.TEST_ICON_APPS[it] ?: "?") }
        val result = IconService(ctx, log).saveIcons(icons)
        if (result.isEmpty()) {
            log("Kein Ergebnis – der Dienst ließ sich nicht nutzen (Details oben).")
        } else {
            result.forEach { (pkg, r) -> log("  $pkg → $r") }
        }
        if (Shell.granted()) {
            sh("Framework-Suche (Shell)", "for j in /system_ext/framework/*.jar /system/framework/*.jar /product/framework/*.jar; do unzip -l \"\$j\" 2>/dev/null | grep -q dex && (unzip -p \"\$j\" '*.dex' 2>/dev/null | grep -a -q 'miui/content/res/IThemeService' && echo \"gefunden: \$j\"); done 2>&1 | head -10")
            sh("Eigene Icons im System", "ls -la /data/system/theme/large_icons 2>&1 | head -20; ls -la /data/system/theme/ 2>&1 | grep -i icon")
            sh("Protokoll", "logcat -d -t 3000 2>/dev/null | grep -v -E 'SDM|OomAdjuster|MiInputBoost' | grep -i -E 'icon|ThemeService|customiz' | tail -40", 6000)
        }
        log("Bitte prüfen: Haben Einstellungen, Kamera, Galerie und Uhr jetzt ein gelbes Icon? Evtl. Startbildschirm kurz neu laden (andere Seite und zurück).")
    }

    // ---------------------------------------------------------------- Test 6b: Varianten
    fun stage6bVariants() {
        log("== Test 6b: Varianten für den Icon-Dienst ==")
        val pkg = "com.android.settings"
        val comp = ctx.packageManager.getLaunchIntentForPackage(pkg)?.component
        log("Startbildschirm-Eintrag von $pkg: ${comp?.flattenToString() ?: "nicht gefunden"}")
        val small = TestImages.icon("E")
        val big = android.graphics.Bitmap.createScaledBitmap(small, 432, 432, true)
        val keys = buildList {
            add(pkg)
            if (comp != null) { add(comp.flattenToString()); add(comp.flattenToShortString()); add(comp.className); add("$pkg#${comp.className}") }
        }.distinct()

        // Icon-Paket für saveIcon(pfad) in den Ordner der Designs-App legen (die App darf dort sicher lesen).
        val iconsZip = MtzBuilder.zip(TestImages.TEST_ICON_APPS.mapValues { TestImages.png(TestImages.icon(it.value)) }
            .mapKeys { "res/drawable-xxhdpi/${it.key}.png" })
        val local = File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "ratio_icons.zip").apply { writeBytes(iconsZip) }
        val tmFiles = "/sdcard/Android/data/$tm/files"
        val paths = mutableListOf(local.absolutePath)
        if (Shell.granted()) {
            sh("Icon-Paket in Designs-Ordner legen", "cp '${local.absolutePath}' $tmFiles/ratio_icons.zip && cp '${local.absolutePath}' $tmFiles/icons && chmod 666 $tmFiles/ratio_icons.zip $tmFiles/icons; ls -la $tmFiles | head")
            paths.add(0, "$tmFiles/icons"); paths.add(0, "$tmFiles/ratio_icons.zip")
            Shell.run("logcat -c")
        }

        val svc = IconService(ctx, log)
        svc.withBinder { b ->
            for (k in keys) {
                log("  saveCustomizedIcon(\"$k\", 192px) → ${svc.call(b, "saveCustomizedIcon", k, small)}")
                log("  saveCustomizedIcon(\"$k\", 432px) → ${svc.call(b, "saveCustomizedIcon", k, big)}")
            }
            for (p in paths) log("  saveIcon(\"$p\") → ${svc.call(b, "saveIcon", p)}")
        }
        if (Shell.granted()) {
            Thread.sleep(1500)
            sh("Protokoll der Designs-App", "p=\$(pidof com.android.thememanager); echo pid=\$p; [ -n \"\$p\" ] && logcat -d --pid=\$p 2>/dev/null | tail -80", 9000)
            sh("Theme-Ordner danach", "ls -la /data/system/theme | head -40; ls -la /data/system/theme/large_icons 2>&1 | head")
        }
        log("Bitte prüfen: Hat Einstellungen (oder Kamera/Galerie/Uhr) jetzt ein gelbes Icon?")
    }

    // ---------------------------------------------------------------- Test 7: Import über Xiaomis Backup-App
    private val lastBackupId get() = File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "last_backup_id.txt")

    private fun backupDevice(): MiuiBackup.Device {
        val pm = ctx.packageManager
        val info = pm.getPackageInfo(tm, android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES)
        val sigs = info.signingInfo?.apkContentsSigners.orEmpty().map { it.toCharsString() }
        val installer = runCatching { pm.getInstallSourceInfo(tm).installingPackageName.orEmpty() }.getOrDefault("")
        val os = Shell.run("getprop ro.mi.os.version.incremental").out.ifBlank { Build.DISPLAY }
        val free = runCatching { android.os.Environment.getExternalStorageDirectory().usableSpace }.getOrDefault(0L)
        return MiuiBackup.Device(info.longVersionCode, Build.VERSION.SDK_INT, installer, sigs, Build.DEVICE, os, free)
    }

    fun stage7Backup() {
        log("== Test 7: Theme als Backup für Xiaomis Backup-App ==")
        if (!Shell.granted()) { log("Shizuku fehlt."); return }
        val dev = backupDevice()
        log("Designs-App ${dev.versionCode}, Signaturen: ${dev.signatures.size}, Installer: ${dev.installer.ifBlank { "-" }}")
        if (dev.signatures.isEmpty()) { log("Signatur der Designs-App nicht lesbar – Abbruch."); return }

        val icons = TestImages.TEST_ICON_APPS.mapValues { TestImages.png(TestImages.icon(it.value)) }
        val home = TestImages.jpg(TestImages.wallpaper(Color.rgb(20, 160, 90), Color.rgb(10, 60, 120), "Test 7 · Start"))
        val lock = TestImages.jpg(TestImages.wallpaper(Color.rgb(20, 20, 30), Color.rgb(20, 160, 90), "Test 7 · Sperre"))
        val lockMaml = MtzBuilder.testLockscreen("RATIOTHEMES TEST 7")
        val parts = linkedMapOf(
            "icons" to MtzBuilder.zip(icons.mapKeys { "res/drawable-xxhdpi/${it.key}.png" }),
            "lockstyle" to MtzBuilder.zip(mapOf("advance/manifest.xml" to lockMaml.toByteArray())),
            "wallpaper" to home,
            "lockscreen" to lock,
        )
        val mtz = MtzBuilder.build(MtzBuilder.Parts(title = "RatioThemes Test 7", homeWallpaperJpg = home, lockWallpaperJpg = lock,
            icons = icons, lockscreenManifest = lockMaml, previewJpg = home))
        val built = MiuiBackup.build("RatioThemes Test 7", parts, mtz, mapOf("preview_cover_0.jpg" to home), dev)
        val dir = File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "bak").apply { deleteRecursively(); mkdirs() }
        File(dir, MiuiBackup.BAK_NAME).writeBytes(built.bak)
        File(dir, "descript.xml").writeText(MiuiBackup.descriptXml(built.bak.size.toLong(), dev))
        lastBackupId.writeText(built.themeId)
        val folder = "/sdcard/MIUI/backup/AllBackup/" + java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.US).format(java.util.Date())
        sh("Backup ablegen", "mkdir -p '$folder' && cp '${dir.absolutePath}/${MiuiBackup.BAK_NAME}' '${dir.absolutePath}/descript.xml' '$folder/' && ls -la '$folder'")
        log("Theme-ID: ${built.themeId} (${built.bak.size / 1024} KB)")
        val i = Intent("miui.intent.backup.LOCAL_HOME_ACTIVITY").apply {
            component = android.content.ComponentName("com.miui.backup", "com.miui.backup.local.LocalHomeActivity")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { ctx.startActivity(i); log("Backup-App geöffnet.") }
            .onFailure { log("Backup-App ließ sich nicht direkt öffnen (${it.javaClass.simpleName}). Bitte von Hand: Einstellungen → Über das Telefon → Sichern und wiederherstellen → Dieses Gerät.") }
        log("In der Backup-App: Wiederherstellen → das neueste Backup (gerade eben, Designs) wählen → Wiederherstellen. Danach zurück und „7b“ tippen.")
    }

    fun stage7Open() {
        log("== Test 7b: wiederhergestelltes Theme öffnen ==")
        if (!Shell.granted()) { log("Shizuku fehlt."); return }
        val id = runCatching { lastBackupId.readText().trim() }.getOrNull() ?: run { log("Erst Test 7 ausführen."); return }
        val r = sh("Im Katalog angekommen?", "ls -la $tmData/meta/theme/$id.mrm $tmData/content/icons/ 2>&1 | head; ls -la /sdcard/Android/data/$tm/files/MIUI/theme/ 2>&1 | head")
        if (!r.text().contains("$id.mrm") || r.text().contains("No such file")) {
            log("Theme ist (noch) nicht im Katalog – wurde die Wiederherstellung abgeschlossen?")
        }
        Shell.run("logcat -c")
        sh("Designs-App öffnen", "am start -a android.intent.action.VIEW -c android.intent.category.DEFAULT -n $tm/.activity.ThemeDetailActivity -d 'ViewLocalResource://view.local.resource#$id' 2>&1")
        log("Erscheint „RatioThemes Test 7“ mit „Anwenden“? Dann tippen, ca. 10 s warten, zurück und „7c“ tippen.")
    }

    fun stage7Result() {
        log("== Test 7c: Ergebnis ==")
        if (!Shell.granted()) { log("Shizuku fehlt."); return }
        sh("Aktives Theme", "stat -c 'geändert: %y' /data/system/theme; ls -la /data/system/theme | head -30")
        sh("Rechte", "ls -la /data/system/theme/rights")
        sh("Lizenzprüfung/Anwenden im Protokoll",
            "logcat -d 2>/dev/null | grep -i -E 'DrmService|CheckRights|downloadRights|ModuleApplyUtils|Applying theme|ThemeDebug|isLegal|rights file' | tail -60", 8000)
    }

    // ---------------------------------------------------------------- Test 5: eigener Bibliothek-Eintrag
    private val stagingDir get() = File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "lib")

    /**
     * Legt das Test-Theme so in die Bibliothek der Designs-App, wie sie selbst Themes ablegt
     * (meta/<teil>/<id>.mrm als JSON, content/<teil>/<id>.mrc als Rohdaten) und öffnet es dort.
     */
    fun stage5LibraryImport() {
        log("== Test 5: eigenes Theme in die Bibliothek der Designs-App ==")
        if (!Shell.granted()) { log("Shizuku fehlt."); return }
        removeOwnEntries(quiet = true)

        val icons = TestImages.TEST_ICON_APPS.mapValues { TestImages.png(TestImages.icon(it.value)) }
        val home = TestImages.jpg(TestImages.wallpaper(Color.rgb(20, 160, 90), Color.rgb(10, 60, 120), "Test 5 · Start"))
        val lock = TestImages.jpg(TestImages.wallpaper(Color.rgb(20, 20, 30), Color.rgb(20, 160, 90), "Test 5 · Sperre"))
        val parts = linkedMapOf(
            "icons" to MtzBuilder.zip(icons.mapKeys { "res/drawable-xxhdpi/${it.key}.png" }),
            "lockstyle" to MtzBuilder.zip(mapOf("advance/manifest.xml" to MtzBuilder.testLockscreen("RATIOTHEMES TEST 5").toByteArray())),
            "lockscreen" to lock,
            "wallpaper" to home,
        )
        val lib = LibraryRecords.build("RatioThemes Test 5", parts, previewJpg = home)

        // In den eigenen App-Ordner schreiben, dann per Shell in die Bibliothek kopieren.
        stagingDir.deleteRecursively()
        for ((rel, bytes) in lib.files) File(stagingDir, rel).apply { parentFile?.mkdirs() }.writeBytes(bytes)
        log("Einträge vorbereitet: Theme ${lib.themeId}, Teile ${lib.partIds.keys.joinToString()}")

        sh("In Bibliothek kopieren", "cp -r '${stagingDir.absolutePath}/.' $tmData/ && " +
            lib.files.keys.joinToString(" ") { "chmod 660 $tmData/$it;" } +
            " ls -la $tmData/meta/theme/${lib.themeId}.mrm $tmData/content/icons/${lib.partIds["icons"]}.mrc")
        Shell.run("echo ${lib.themeId} > $tmData/../.ratiothemes_last")

        sh("Designs-App neu starten und Eintrag öffnen",
            "am force-stop $tm; sleep 1; am start -a android.intent.action.VIEW -d 'ViewLocalResource://view.local.resource#${lib.themeId}' 2>&1")
        log("Jetzt in der Designs-App: Wird „RatioThemes Test 5“ angezeigt? Dann bitte auf „Anwenden“ tippen, " +
            "danach zurück in RatioThemes und „5b · Ergebnis prüfen“ tippen.")
    }

    fun stage5Result() {
        log("== Test 5b: Ergebnis ==")
        if (!Shell.granted()) { log("Shizuku fehlt."); return }
        sh("Aktives Theme", "stat -c 'geändert: %y' /data/system/theme; ls -la /data/system/theme | head -30")
        sh("Rechte im aktiven Theme", "ls -la /data/system/theme/rights")
        sh("Bibliothek: unser Eintrag", "id=\$(cat $tmData/../.ratiothemes_last 2>/dev/null); echo \$id; ls -la $tmData/meta/theme/\$id.mrm 2>&1")
        sh("Systemprotokoll (Theme/Lizenz)",
            "logcat -d 2>/dev/null | grep -v -E 'SDM|OomAdjuster|MiInputBoost' | grep -i -E 'theme|drm|rights|legal|trial|413' | tail -150", 12000)
    }

    fun removeOwnEntries(quiet: Boolean = false) {
        if (!quiet) log("== Eigene Test-Einträge entfernen ==")
        if (!Shell.granted()) { if (!quiet) log("Shizuku fehlt."); return }
        val r = Shell.run("cd $tmData && for f in \$(grep -l -r '\"ratioThemes\"' meta 2>/dev/null); do " +
            "id=\$(basename \$f .mrm); d=\$(dirname \$f | sed 's#^meta/##'); rm -f \"\$f\" \"content/\$d/\$id.mrc\"; rm -rf \"preview/theme/\$id\"; echo entfernt: \$d/\$id; done")
        if (!quiet) log(r.text().ifBlank { "Nichts zu entfernen." })
    }

    // ---------------------------------------------------------------- Bibliothek komplett auslesen
    /** Schreibt alles, was zum Nachbauen eines lokalen Imports nötig ist, in eine Textdatei und gibt sie zurück. */
    fun dumpLibrary(): File? {
        log("== Bibliothek auslesen ==")
        if (!Shell.granted()) { log("Shizuku fehlt."); return null }
        val sb = StringBuilder()
        fun part(title: String, cmd: String) {
            val r = Shell.run(cmd, 60)
            sb.append("\n\n########## ").append(title).append("\n\$ ").append(cmd).append("\n").append(r.text())
        }
        part("Import-Dateien", "for f in $tmData/import/theme/*; do echo \"--- \$f\"; cat \"\$f\"; echo; done")
        part("Import-IDs in meta suchen", "for f in $tmData/import/theme/*; do id=\$(basename \"\$f\" .mrm); grep -rl \"\$id\" $tmData/meta 2>/dev/null; done | sort -u")
        part("Meta-Ordner", "for d in $tmData/meta/*; do echo \"--- \$d\"; ls -la \"\$d\"; done")
        part("Neuester Theme-Eintrag (voll)", "f=\$(ls -t $tmData/meta/theme/*.mrm | head -1); echo \$f; cat \"\$f\"")
        part("Je ein Teil-Eintrag (voll)", "for d in icons lockscreen lockstyle wallpaper launcher; do f=\$(ls -t $tmData/meta/\$d/*.mrm 2>/dev/null | head -1); echo \"--- \$d: \$f\"; [ -n \"\$f\" ] && cat \"\$f\"; echo; done")
        part("Content-Größen", "ls -laR $tmData/content | head -120")
        part("Preview-Ordner", "ls -laR $tmData/preview | head -60")
        part("Rechte (Bibliothek)", "ls -la $tmData/rights/theme; for f in \$(ls -t $tmData/rights/theme/*.mra | head -1); do echo \"--- \$f\"; head -c 2500 \"\$f\"; done")
        part("Aktives Theme: config.config", "cat /data/system/theme/config.config")
        part("Aktives Theme: rights", "ls -la /data/system/theme/rights")
        part("Designs-App: Links und Aktivitäten", "dumpsys package $tm | grep -i -E 'ViewLocalResource|scheme|Import|LocalResource|mtz|Activity' | head -120")
        part("Designs-App: Protokoll", "logcat -d 2>/dev/null | grep -i -E 'thememanager|ThemeReceiver|DrmManager|isLegal|downloadRight|CHECK_TIME' | grep -v SDM | tail -120")
        val dir = ctx.getExternalFilesDir(null) ?: ctx.filesDir
        val f = File(dir, "bibliothek-${System.currentTimeMillis() / 1000}.txt")
        f.writeText(sb.toString())
        log("Fertig: ${f.name} (${f.length() / 1024} KB). Wird jetzt zum Teilen angeboten.")
        return f
    }

    // ---------------------------------------------------------------- Zurücksetzen beobachten
    fun checkStillActive() {
        log("== Hält das Theme? ==")
        if (!Shell.granted()) { log("Shizuku fehlt."); return }
        sh("Aktives Theme", "stat -c 'geändert: %y' /data/system/theme 2>&1; ls /data/system/theme 2>&1 | head -20")
        sh("Rücksetz-Hinweise im Protokoll", "logcat -d -t 4000 2>/dev/null | grep -i -E 'CHECK_TIME|restore|reset.*theme|trial' | tail -30", 4000)
    }
}
