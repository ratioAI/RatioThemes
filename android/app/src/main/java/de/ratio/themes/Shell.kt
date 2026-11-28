package de.ratio.themes

import android.content.pm.PackageManager
import rikka.shizuku.Shizuku
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/** Führt Shell-Befehle mit den Rechten von Shizuku (ADB-Shell) aus. */
object Shell {

    data class Result(val code: Int, val out: String, val err: String) {
        val ok get() = code == 0
        fun text() = listOf(out, err).filter { it.isNotBlank() }.joinToString("\n")
    }

    fun running(): Boolean = try { Shizuku.pingBinder() } catch (_: Throwable) { false }

    fun granted(): Boolean = running() && try {
        Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    } catch (_: Throwable) { false }

    /** UID des Shizuku-Dienstes: 2000 = ADB-Shell, 0 = Root. */
    fun uid(): Int = try { Shizuku.getUid() } catch (_: Throwable) { -1 }

    fun run(cmd: String, timeoutSec: Long = 30): Result {
        if (!granted()) return Result(-1, "", "Shizuku nicht bereit")
        return try {
            // Shizuku.newProcess ist in API 13 nicht öffentlich, aber stabil vorhanden.
            val m = Shizuku::class.java.getDeclaredMethod(
                "newProcess", Array<String>::class.java, Array<String>::class.java, String::class.java
            )
            m.isAccessible = true
            val p = m.invoke(null, arrayOf("sh", "-c", cmd), null, null) as Process
            val out = StringBuilder()
            val err = StringBuilder()
            val t1 = thread { runCatching { out.append(p.inputStream.bufferedReader().readText()) } }
            val t2 = thread { runCatching { err.append(p.errorStream.bufferedReader().readText()) } }
            // Nicht p.waitFor(timeout, unit) verwenden: Shizukus RemoteProcess wirft dort
            // IllegalArgumentException statt IllegalThreadStateException. Darum blockierend in eigenem Thread warten.
            var code: Int? = null
            val waiter = thread { runCatching { code = p.waitFor() } }
            waiter.join(TimeUnit.SECONDS.toMillis(timeoutSec))
            val done = code != null
            if (!done) runCatching { p.destroy() }
            t1.join(2000)
            t2.join(2000)
            Result(code ?: -2, out.toString().trim(), err.toString().trim() + if (done) "" else " (Zeitüberschreitung)")
        } catch (t: Throwable) {
            Result(-3, "", "${t.javaClass.simpleName}: ${t.cause?.message ?: t.message}")
        }
    }
}
