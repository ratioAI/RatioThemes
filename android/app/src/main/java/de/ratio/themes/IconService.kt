package de.ratio.themes

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.graphics.Bitmap
import android.os.IBinder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Spricht den exportierten ThemeService der Designs-App an (Aktion com.miui.service.THEMESERVICE).
 * Er bietet saveCustomizedIcon(paketname, bitmap): ein eigenes Icon für eine einzelne App.
 * Das Interface miui.content.res.IThemeService liegt im System (HyperOS-Framework), deshalb per Reflection.
 * Braucht weder Root noch Shizuku.
 */
class IconService(private val ctx: Context, private val log: (String) -> Unit) {

    private val tm = "com.android.thememanager"

    fun <T> withService(timeoutSec: Long = 10, block: (Any) -> T): T? {
        var binder: IBinder? = null
        val latch = CountDownLatch(1)
        val conn = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, service: IBinder?) { binder = service; latch.countDown() }
            override fun onServiceDisconnected(name: ComponentName?) {}
        }
        val intent = Intent("com.miui.service.THEMESERVICE").setPackage(tm)
        val bound = try { ctx.bindService(intent, conn, Context.BIND_AUTO_CREATE) } catch (t: Throwable) {
            log("bindService fehlgeschlagen: ${t.javaClass.simpleName}: ${t.message}"); false
        }
        if (!bound) { log("ThemeService nicht gefunden oder nicht erlaubt."); return null }
        try {
            if (!latch.await(timeoutSec, TimeUnit.SECONDS) || binder == null) { log("ThemeService antwortet nicht."); return null }
            val stub = Class.forName("miui.content.res.IThemeService\$Stub")
            val service = stub.getMethod("asInterface", IBinder::class.java).invoke(null, binder)
                ?: run { log("asInterface lieferte null."); return null }
            val methods = service.javaClass.methods.filter { it.declaringClass.name.contains("IThemeService") }
            log("ThemeService verbunden. Methoden: " + methods.joinToString { "${it.name}(${it.parameterTypes.joinToString { p -> p.simpleName }})" })
            return block(service)
        } catch (t: Throwable) {
            log("Fehler: ${t.javaClass.simpleName}: ${t.cause?.message ?: t.message}")
            return null
        } finally {
            runCatching { ctx.unbindService(conn) }
        }
    }

    /** Gibt je Paket zurück, ob die Designs-App das Icon angenommen hat. */
    fun saveIcons(icons: Map<String, Bitmap>): Map<String, String> = withService { service ->
        val m = service.javaClass.getMethod("saveCustomizedIcon", String::class.java, Bitmap::class.java)
        icons.mapValues { (pkg, bmp) ->
            runCatching { m.invoke(service, pkg, bmp)?.toString() ?: "null" }
                .getOrElse { "Fehler: ${it.cause?.javaClass?.simpleName ?: it.javaClass.simpleName}: ${it.cause?.message ?: it.message}" }
        }
    } ?: emptyMap()
}
