package com.ava.budswidget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path

/**
 * Renders short strings like "92%" into a bitmap with the generated NumberFont:
 * either thin stroked line digits or dot-matrix digits. The ImageView scales it to its height.
 */
object DotMatrix {
    // The widget is built at several scales at once; reuse one bitmap per text so the
    // RemoteViews bitmap cache stores it once instead of once per scale.
    private val cache = object : LinkedHashMap<Pair<String, Int>, Bitmap>(8, 0.75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<Pair<String, Int>, Bitmap>) = size > 6
    }

    @Synchronized
    fun render(text: String, color: Int, fontId: String = "dots"): Bitmap = cache.getOrPut("$fontId|$text" to color) {
        val tf = WidgetFonts.typeface(WidgetFonts.byId(fontId))
        when {
            tf != null -> WidgetFonts.renderText(text, color, tf)
            NumberFont.LINES -> renderLines(text, color)
            else -> renderDots(text, color)
        }
    }

    // ---------------------------------------------------------------- thin line font
    private const val SCALE = 8f   // px per font unit

    private fun renderLines(text: String, color: Int): Bitmap {
        val glyphs = text.mapNotNull { NumberFont.lines[it] }
        val pad = NumberFont.LINE_STROKE
        val widthUnits = glyphs.sumOf { it.first.toDouble() }.toFloat() +
            NumberFont.LINE_GAP * (glyphs.size - 1).coerceAtLeast(0) + pad * 2
        val w = (widthUnits * SCALE).toInt().coerceAtLeast(1)
        val h = ((NumberFont.LINE_H + pad * 2) * SCALE).toInt()
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.STROKE
            strokeWidth = NumberFont.LINE_STROKE * SCALE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        var x = pad
        for ((gw, d) in glyphs) {
            c.drawPath(parsePath(d, x, pad, SCALE), paint)
            x += gw + NumberFont.LINE_GAP
        }
        return bmp
    }

    /** Parses absolute M/L/C/Z path data (what the generator emits), offset and scaled. */
    private fun parsePath(d: String, ox: Float, oy: Float, s: Float): Path {
        val path = Path()
        val tokens = Regex("[MLCZ]|-?\\d*\\.?\\d+").findAll(d).map { it.value }.toList()
        var i = 0
        var cmd = 'M'
        fun num() = tokens[i++].toFloat()
        fun px() = (num() + ox) * s
        fun py() = (num() + oy) * s
        while (i < tokens.size) {
            val t = tokens[i]
            if (t.length == 1 && t[0].isLetter()) { cmd = t[0]; i++; if (cmd == 'Z') { path.close(); continue } }
            when (cmd) {
                'M' -> { path.moveTo(px(), py()); cmd = 'L' }
                'L' -> path.lineTo(px(), py())
                'C' -> path.cubicTo(px(), py(), px(), py(), px(), py())
                else -> i++
            }
        }
        return path
    }

    // ---------------------------------------------------------------- dot-matrix font
    private const val PITCH = 12f

    private fun renderDots(text: String, color: Int): Bitmap {
        val glyphs = NumberFont.dots
        val cols = text.sumOf { (glyphs[it]?.first()?.length ?: 3) + 1 } - 1
        val w = (cols * PITCH).toInt().coerceAtLeast(1)
        val h = (NumberFont.ROWS * PITCH).toInt()
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
        val ghost = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            alpha = (255 * NumberFont.GHOST_ALPHA).toInt()
        }
        val radius = PITCH * NumberFont.DOT_RADIUS
        var x0 = 0
        for (ch in text) {
            val g = glyphs[ch]
            if (g == null) { x0 += 4; continue }
            for ((row, line) in g.withIndex()) {
                for ((col, bit) in line.withIndex()) {
                    val cx = (x0 + col) * PITCH + PITCH / 2
                    val cy = row * PITCH + PITCH / 2
                    if (bit == '1') c.drawCircle(cx, cy, radius, paint)
                    else if (NumberFont.GHOST_ALPHA > 0f) c.drawCircle(cx, cy, radius * 0.85f, ghost)
                }
            }
            x0 += g.first().length + 1
        }
        return bmp
    }
}
