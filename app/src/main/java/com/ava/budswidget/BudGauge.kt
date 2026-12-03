package com.ava.budswidget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter

/**
 * Round widget: an earbud that is its own charge gauge. A faint outline shows the whole bud,
 * and the solid bud in the chosen colour fills it from the bottom up to the charge.
 */
object BudGauge {
    private const val H = 320   // px; the ImageView scales it down

    // The widget is built at several scales at once: one bitmap object per picture lets the
    // RemoteViews bitmap cache store it once.
    private val cache = object : LinkedHashMap<String, Bitmap>(8, 0.75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<String, Bitmap>) = size > 6
    }

    @Synchronized
    fun render(ctx: Context, left: Boolean, pct: Int, color: Int): Bitmap = cache.getOrPut("$left|$pct|$color") {
        val w = (H * WidgetSizes.BUD_ASPECT).toInt()
        val bmp = Bitmap.createBitmap(w, H, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        ctx.getDrawable(if (left) R.drawable.bud_left_outline else R.drawable.bud_right_outline)!!.mutate().apply {
            setBounds(0, 0, w, H)
            alpha = (255 * WidgetSizes.R_EMPTY_ALPHA).toInt()
            draw(c)
        }
        val top = H * (1f - pct.coerceIn(0, 100) / 100f)
        c.save()
        c.clipRect(0f, top, w.toFloat(), H.toFloat())
        ctx.getDrawable(if (left) R.drawable.bud_left else R.drawable.bud_right)!!.mutate().apply {
            setBounds(0, 0, w, H)
            // the white bud times the colour: the body takes the colour, its drawn lines stay a shade darker
            if (color != Color.WHITE) colorFilter = PorterDuffColorFilter(color, PorterDuff.Mode.MULTIPLY)
            draw(c)
        }
        c.restore()
        bmp
    }
}
