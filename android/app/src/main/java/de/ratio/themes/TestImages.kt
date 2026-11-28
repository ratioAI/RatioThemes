package de.ratio.themes

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import java.io.ByteArrayOutputStream

/** Erzeugt auffällige Testbilder, damit man auf dem Handy sofort sieht, was angewendet wurde. */
object TestImages {

    const val W = 1440
    const val H = 3200

    fun wallpaper(top: Int, bottom: Int, label: String): Bitmap {
        val bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, 0f, H.toFloat(), top, bottom, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, W.toFloat(), H.toFloat(), p)
        p.shader = null
        p.color = Color.WHITE
        p.textAlign = Paint.Align.CENTER
        p.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        p.textSize = 110f
        c.drawText(label, W / 2f, H * 0.78f, p)
        p.textSize = 60f
        p.alpha = 200
        c.drawText("RatioThemes Test", W / 2f, H * 0.78f + 110f, p)
        return bmp
    }

    /** Knallgelbes Icon mit schwarzem Buchstaben: eindeutig als Test-Icon erkennbar. */
    fun icon(letter: String): Bitmap {
        val s = 192
        val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = Color.rgb(255, 212, 0)
        c.drawRoundRect(RectF(6f, 6f, s - 6f, s - 6f), 48f, 48f, p)
        p.color = Color.BLACK
        p.textAlign = Paint.Align.CENTER
        p.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        p.textSize = 110f
        val y = s / 2f - (p.descent() + p.ascent()) / 2f
        c.drawText(letter, s / 2f, y, p)
        return bmp
    }

    fun jpg(b: Bitmap, q: Int = 90): ByteArray =
        ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, q, it) }.toByteArray()

    fun png(b: Bitmap): ByteArray =
        ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()

    /** Apps, die im Test-Theme ein gelbes Icon bekommen. */
    val TEST_ICON_APPS = mapOf(
        "com.android.settings" to "E",
        "com.android.camera" to "K",
        "com.miui.gallery" to "G",
        "com.android.deskclock" to "U",
        "com.miui.calculator" to "R",
        "com.android.thememanager" to "D",
        "com.miui.notes" to "N",
        "com.miui.weather2" to "W",
    )
}
