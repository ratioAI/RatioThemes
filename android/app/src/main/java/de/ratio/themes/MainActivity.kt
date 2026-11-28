package de.ratio.themes

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {

    private var shizukuTick by mutableStateOf(0)
    private val permListener = Shizuku.OnRequestPermissionResultListener { _, _ -> shizukuTick++ }
    private val binderListener = Shizuku.OnBinderReceivedListener { shizukuTick++ }
    private val deadListener = Shizuku.OnBinderDeadListener { shizukuTick++ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        runCatching { org.lsposed.hiddenapibypass.HiddenApiBypass.addHiddenApiExemptions("") }
        Shizuku.addRequestPermissionResultListener(permListener)
        Shizuku.addBinderReceivedListenerSticky(binderListener)
        Shizuku.addBinderDeadListener(deadListener)
        setContent {
            val dark = isSystemInDarkTheme()
            MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
                Surface(Modifier.fillMaxSize()) { Screen() }
            }
        }
    }

    override fun onDestroy() {
        Shizuku.removeRequestPermissionResultListener(permListener)
        Shizuku.removeBinderReceivedListener(binderListener)
        Shizuku.removeBinderDeadListener(deadListener)
        super.onDestroy()
    }

    private fun shizukuInstalled(): Boolean = try {
        packageManager.getPackageInfo("moe.shizuku.privileged.api", 0); true
    } catch (_: PackageManager.NameNotFoundException) { false }

    private fun requestShizuku() {
        try {
            if (Shizuku.isPreV11()) return
            Shizuku.requestPermission(1)
        } catch (_: Throwable) { }
    }

    private fun openShizuku() {
        val launch = packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")
        val i = launch ?: Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=moe.shizuku.privileged.api"))
        startActivity(i)
    }

    private fun share(text: String) {
        val i = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "RatioThemes Testprotokoll")
            putExtra(Intent.EXTRA_TEXT, text)
        }
        startActivity(Intent.createChooser(i, "Protokoll teilen"))
    }

    private fun shareFile(f: java.io.File) {
        val uri = androidx.core.content.FileProvider.getUriForFile(this, "$packageName.files", f)
        val i = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, f.name)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(i, "Datei teilen"))
    }

    @Composable
    private fun Screen() {
        val scope = rememberCoroutineScope()
        var log by remember { mutableStateOf("") }
        var busy by remember { mutableStateOf(false) }
        var running by remember { mutableStateOf(false) }
        var granted by remember { mutableStateOf(false) }
        val time = remember { SimpleDateFormat("HH:mm:ss", Locale.GERMANY) }

        val append: (String) -> Unit = { line -> log += "[${time.format(Date())}] $line\n" }
        val probe = remember { Probe(applicationContext) { line -> runOnUiThread { append(line) } } }

        LaunchedEffect(shizukuTick) {
            while (true) {
                running = Shell.running()
                granted = Shell.granted()
                delay(2000)
            }
        }

        fun go(block: Probe.() -> Unit) {
            if (busy) return
            busy = true
            scope.launch {
                withContext(Dispatchers.IO) { runCatching { probe.block() }.onFailure { append("FEHLER: ${it.message}") } }
                busy = false
            }
        }

        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("RatioThemes", fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Text("Meilenstein 0 · Machbarkeitstest", color = MaterialTheme.colorScheme.onSurfaceVariant)

            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Shizuku", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                    val status = when {
                        !shizukuInstalled() -> "Nicht installiert. Bitte aus dem Play Store installieren und über kabelloses Debugging starten."
                        !running -> "Installiert, aber nicht gestartet. In Shizuku auf „Über kabelloses Debugging starten“ tippen."
                        !granted -> "Läuft. RatioThemes braucht noch die Berechtigung."
                        else -> "Bereit (UID ${Shell.uid()})"
                    }
                    Text(status)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { openShizuku() }) { Text(if (shizukuInstalled()) "Shizuku öffnen" else "Installieren") }
                        if (running && !granted) Button(onClick = { requestShizuku() }) { Text("Berechtigung erteilen") }
                    }
                }
            }

            Text("Tests", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
            Button(onClick = { go { diagnose() } }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("0 · Diagnose") }
            Button(onClick = { go { stage1Wallpaper() } }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("1 · Hintergrund setzen") }
            Button(onClick = { go { stage2FullTheme() } }, enabled = !busy && granted, modifier = Modifier.fillMaxWidth()) { Text("2 · Volles Test-Theme anwenden") }
            Button(onClick = { go { stage3Check() } }, enabled = !busy && granted, modifier = Modifier.fillMaxWidth()) { Text("3 · Icons und Lizenz prüfen") }
            Button(onClick = { go { stage7Backup() } }, enabled = !busy && granted, modifier = Modifier.fillMaxWidth()) { Text("7 · Theme über Xiaomi-Backup importieren") }
            Button(onClick = { go { stage7Open() } }, enabled = !busy && granted, modifier = Modifier.fillMaxWidth()) { Text("7b · In Designs-App öffnen") }
            Button(onClick = { go { stage7Result() } }, enabled = !busy && granted, modifier = Modifier.fillMaxWidth()) { Text("7c · Ergebnis prüfen") }
            Button(onClick = { go { stage6IconService() } }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("6 · Icons über Designs-Dienst setzen") }
            Button(onClick = { go { stage6bVariants() } }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("6b · Icon-Dienst: Varianten testen") }
            Button(onClick = { go { stage5LibraryImport() } }, enabled = !busy && granted, modifier = Modifier.fillMaxWidth()) { Text("5 · Eigenes Theme in Designs-App legen") }
            Button(onClick = { go { stage5Result() } }, enabled = !busy && granted, modifier = Modifier.fillMaxWidth()) { Text("5b · Ergebnis prüfen") }
            OutlinedButton(onClick = { go { removeOwnEntries() } }, enabled = !busy && granted, modifier = Modifier.fillMaxWidth()) { Text("Test-Einträge entfernen") }
            Button(onClick = {
                if (!busy) {
                    busy = true
                    scope.launch {
                        val f = withContext(Dispatchers.IO) { runCatching { probe.dumpLibrary() }.getOrNull() }
                        busy = false
                        if (f != null) shareFile(f)
                    }
                }
            }, enabled = !busy && granted, modifier = Modifier.fillMaxWidth()) { Text("4 · Bibliothek auslesen (Datei zur Auswertung)") }
            OutlinedButton(onClick = { go { checkStillActive() } }, enabled = !busy && granted, modifier = Modifier.fillMaxWidth()) { Text("Hält das Theme noch?") }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { share(log) }, enabled = log.isNotEmpty()) { Text("Protokoll teilen") }
                OutlinedButton(onClick = { log = "" }, enabled = !busy) { Text("Leeren") }
            }
            if (busy) Text("Läuft …", color = MaterialTheme.colorScheme.primary)

            Card(Modifier.fillMaxWidth()) {
                SelectionContainer {
                    Text(
                        log.ifEmpty { "Noch keine Ausgabe. Reihenfolge: 0, 1, 2, 3, dann Protokoll teilen." },
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }
        }
    }
}
