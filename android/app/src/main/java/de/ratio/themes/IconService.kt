package de.ratio.themes

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.os.IBinder
import android.os.Parcel
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Setzt eigene App-Icons über den exportierten ThemeService der Designs-App (saveCustomizedIcon).
 * Sein Interface miui.content.res.IThemeService ist auf HyperOS 4 für normale Apps nicht sichtbar.
 * Deshalb holt [findStub] nur die Transaktionsnummer aus fremden Klassenpfaden, aufgerufen wird direkt über den Binder.
 */
class IconService(private val ctx: Context, private val log: (String) -> Unit) {

    private val tm = "com.android.thememanager"
    private val stubName = "miui.content.res.IThemeService\$Stub"

    private fun findStub(): Class<*>? {
        runCatching { return Class.forName(stubName) }
        log("Klasse nicht im eigenen Klassenpfad.")
        if (isSystemApp(tm)) {
            runCatching {
                val cl = ctx.createPackageContext(tm, Context.CONTEXT_INCLUDE_CODE or Context.CONTEXT_IGNORE_SECURITY).classLoader
                return Class.forName(stubName, false, cl).also { log("Klasse über die Designs-App gefunden.") }
            }.onFailure { log("Nicht im Klassenpfad der Designs-App: ${it.javaClass.simpleName}") }
        } else {
            log("Designs-App ist keine System-App, ihr Code wird nicht geladen.")
        }
        val jars = listOf("/system_ext/framework", "/system/framework", "/product/framework")
            .flatMap { d -> java.io.File(d).listFiles { f -> f.name.endsWith(".jar") }?.toList() ?: emptyList() }
            .filter { it.name.contains("miui", true) || it.name.contains("hyper", true) || it.name.contains("xiaomi", true) }
        log("Durchsuche Framework-JARs: ${jars.joinToString { it.name }}")
        for (jar in jars) {
            runCatching {
                val cl = dalvik.system.PathClassLoader(jar.absolutePath, ctx.classLoader)
                return Class.forName(stubName, false, cl).also { log("Klasse gefunden in ${jar.absolutePath}") }
            }
        }
        return null
    }

    // Auf anderen Geräten kann unter diesem Paketnamen eine beliebige App liegen. Ohne Prüfung liefe
    // ihr Code in diesem Prozess, der über Shizuku Shell-Befehle ausführen darf.
    private fun isSystemApp(pkg: String): Boolean = runCatching {
        (ctx.packageManager.getApplicationInfo(pkg, 0).flags and ApplicationInfo.FLAG_SYSTEM) != 0
    }.getOrDefault(false)

    private fun transactionCode(stub: Class<*>?, method: String): Int? = stub?.let {
        runCatching { it.getDeclaredField("TRANSACTION_$method").apply { isAccessible = true }.getInt(null) }.getOrNull()
    }

    fun <T> withBinder(timeoutSec: Long = 10, block: (IBinder) -> T): T? {
        var binder: IBinder? = null
        val latch = CountDownLatch(1)
        val conn = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, service: IBinder?) { binder = service; latch.countDown() }
            override fun onServiceDisconnected(name: ComponentName?) {}
        }
        val intent = Intent("com.miui.service.THEMESERVICE").setPackage(tm)
        val bound = runCatching { ctx.bindService(intent, conn, Context.BIND_AUTO_CREATE) }
            .onFailure { log("bindService fehlgeschlagen: ${it.javaClass.simpleName}: ${it.message}") }.getOrDefault(false)
        if (!bound) { log("ThemeService nicht gefunden oder nicht erlaubt."); return null }
        try {
            if (!latch.await(timeoutSec, TimeUnit.SECONDS) || binder == null) { log("ThemeService antwortet nicht."); return null }
            return block(binder!!)
        } catch (t: Throwable) {
            log("Fehler: ${t.javaClass.simpleName}: ${t.cause?.message ?: t.message}")
            return null
        } finally {
            runCatching { ctx.unbindService(conn) }
        }
    }

    private var cachedStub: Class<*>? = null

    /** Ruft eine Methode mit Signatur (String) bzw. (String, Bitmap) auf; gibt die Antwort als Text zurück. */
    fun call(binder: IBinder, method: String, arg: String, bmp: Bitmap? = null): String {
        val stub = cachedStub ?: findStub().also { cachedStub = it }
        val code = transactionCode(stub, method) ?: return "Transaktion $method unbekannt"
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        return try {
            data.writeInterfaceToken(binder.interfaceDescriptor ?: "miui.content.res.IThemeService")
            data.writeString(arg)
            if (bmp != null) { data.writeInt(1); bmp.writeToParcel(data, 0) }
            binder.transact(code, data, reply, 0)
            reply.readException()
            "${reply.readInt() != 0}"
        } catch (t: Throwable) {
            "Fehler: ${t.javaClass.simpleName}: ${t.message}"
        } finally {
            data.recycle(); reply.recycle()
        }
    }

    /** Gibt je Paket zurück, was die Designs-App geantwortet hat. */
    fun saveIcons(icons: Map<String, Bitmap>): Map<String, String> = withBinder { binder ->
        val descriptor = binder.interfaceDescriptor
        log("ThemeService verbunden. Schnittstelle: $descriptor")
        val stub = findStub()
        if (stub != null) {
            val codes = stub.declaredFields.filter { it.name.startsWith("TRANSACTION_") }
                .joinToString { f -> f.isAccessible = true; "${f.name.removePrefix("TRANSACTION_")}=${f.getInt(null)}" }
            log("Transaktionen: $codes")
        }
        val code = transactionCode(stub, "saveCustomizedIcon")
            ?: run { log("Transaktionsnummer für saveCustomizedIcon unbekannt – breche ab, um nichts Falsches aufzurufen."); return@withBinder emptyMap() }
        icons.mapValues { (pkg, bmp) ->
            val data = Parcel.obtain()
            val reply = Parcel.obtain()
            try {
                data.writeInterfaceToken(descriptor ?: "miui.content.res.IThemeService")
                data.writeString(pkg)
                // AIDL-Format für Parcelable-Parameter: 1 = vorhanden, dann der Inhalt
                data.writeInt(1)
                bmp.writeToParcel(data, 0)
                binder.transact(code, data, reply, 0)
                reply.readException()
                "Antwort: ${reply.readInt() != 0}"
            } catch (t: Throwable) {
                "Fehler: ${t.javaClass.simpleName}: ${t.message}"
            } finally {
                data.recycle(); reply.recycle()
            }
        }
    } ?: emptyMap()
}
