package com.ava.budswidget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import java.io.File

/**
 * Number fonts the user can pick. "dots" is the generated Nothing-style dot matrix; the rest
 * are fonts that already ship on the phone (/system/fonts), loaded at runtime, so nothing is
 * bundled. A font whose file is missing on a given phone is simply not offered.
 */
object WidgetFonts {
    class Font(val id: String, val label: String, val path: String?, val weight: Int = 0)

    val all = listOf(
        Font("dots", "Nothing точки (класика)", null),
        Font("ndot57", "Ndot 57", "/system/fonts/Ndot-57.otf"),
        Font("ntype", "NType 82", "/system/fonts/NType82-Headline.otf"),
        Font("serif", "Serif класичний", "/system/fonts/NotoSerif-Regular.ttf"),
        Font("inter", "Inter Light", "/system/fonts/Inter-Light.otf"),
        Font("flexthin", "Roboto Flex тонкий", "/system/fonts/RobotoFlex-Regular.ttf", weight = 220),
        Font("geist", "Geist", "/system/fonts/Geist-Regular.ttf"),
    )

    val available: List<Font> by lazy { all.filter { it.path == null || File(it.path).canRead() } }

    fun byId(id: String): Font = available.firstOrNull { it.id == id } ?: all.first()

    private val typefaces = HashMap<String, Typeface?>()

    @Synchronized
    fun typeface(f: Font): Typeface? = typefaces.getOrPut(f.id) {
        val path = f.path ?: return@getOrPut null
        runCatching {
            val b = Typeface.Builder(File(path))
            if (f.weight > 0) b.setFontVariationSettings("'wght' ${f.weight}")
            b.build()
        }.getOrNull()
    }

    private const val SIZE = 160f   // px; the ImageView scales the bitmap to its height

    /** Digits at full size, "%" smaller and sitting on the baseline, cropped to the digit height. */
    fun renderText(text: String, color: Int, tf: Typeface): Bitmap {
        val big = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = tf; textSize = SIZE; this.color = color }
        val small = Paint(big).apply { textSize = SIZE * 0.52f }
        val digits = Rect().also { big.getTextBounds("0123456789", 0, 10, it) }
        val num = text.trimEnd('%')
        val pct = text.length > num.length
        val gap = SIZE * 0.04f
        val w = big.measureText(num) + if (pct) gap + small.measureText("%") else 0f
        val pad = SIZE * 0.03f
        val h = digits.height() + pad * 2
        val bmp = Bitmap.createBitmap(w.toInt().coerceAtLeast(1) + 2, h.toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val baseline = pad - digits.top
        c.drawText(num, 0f, baseline, big)
        if (pct) c.drawText("%", big.measureText(num) + gap, baseline, small)
        return bmp
    }
}
