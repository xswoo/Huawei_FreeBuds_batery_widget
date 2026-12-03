package com.ava.budswidget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import kotlin.math.abs

class BudsWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        mgr.updateAppWidget(ids, buildResponsive(ctx, BudsState.load(ctx)))
    }

    companion object {
        private const val LEVELS = WidgetSizes.LEVELS

        fun updateAll(ctx: Context, s: BudsState = BudsState.load(ctx)) {
            val mgr = AppWidgetManager.getInstance(ctx)
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, BudsWidgetProvider::class.java))
            if (ids.isNotEmpty()) mgr.updateAppWidget(ids, buildResponsive(ctx, s))
        }

        /** Charge -> orbit speed level (0 = slowest). Higher charge spins faster. */
        private fun level(pct: Int): Int = if (pct < 0) -1 else (pct / 10).coerceAtMost(LEVELS - 1)

        private fun showOnly(ctx: Context, rv: RemoteViews, prefix: String, index: Int) {
            for (i in 0 until WidgetSizes.STEPS) {
                val id = ctx.resources.getIdentifier("pb_$prefix$i", "id", ctx.packageName)
                rv.setViewVisibility(id, if (i == index) View.VISIBLE else View.GONE)
            }
        }

        /**
         * One copy of the widget per scale; the launcher shows the largest one that fits the
         * real cell, so the design never gets clipped whatever the screen size / density.
         */
        fun buildResponsive(ctx: Context, s: BudsState): RemoteViews =
            RemoteViews(WidgetSizes.layouts.associate { (layout, w, h) ->
                SizeF(w, h) to build(ctx, s, layout, w / WidgetSizes.CARD_W)
            })

        fun build(ctx: Context, s: BudsState, layout: Int = R.layout.widget_buds, scale: Float = 1f): RemoteViews {
            val rv = RemoteViews(ctx.packageName, layout)
            val textColor = ctx.getColor(R.color.dot_text)

            // Background: the gradient card, or a flat card in the colour the user picked.
            val bgColor = Look.bgColor(ctx)
            val bgAlpha = Look.bgAlpha(ctx)
            rv.setViewVisibility(R.id.card_bg, if (bgColor == Look.GRADIENT) View.VISIBLE else View.GONE)
            rv.setViewVisibility(R.id.card_solid, if (bgColor == Look.GRADIENT) View.GONE else View.VISIBLE)
            rv.setInt(R.id.card_bg, "setImageAlpha", bgAlpha)
            rv.setInt(R.id.card_solid, "setColorFilter", bgColor or 0xFF000000.toInt())
            rv.setInt(R.id.card_solid, "setImageAlpha", bgAlpha)

            val l = if (s.connected) s.left else -1
            val r = if (s.connected) s.right else -1
            // The buds report 0 (or nothing) for an earbud that isn't connected.
            val lOn = l in 1..100
            val rOn = r in 1..100
            val known = lOn && rOn
            val none = !lOn && !rOn
            // Only one bud: keep the separate layout and simply leave the other side empty.
            val combined = known && abs(l - r) <= Look.sameThreshold(ctx)

            // No earbud at all: just the big glowing Huawei logo over a glittering card.
            rv.setViewVisibility(R.id.idle_container, if (none) View.VISIBLE else View.GONE)
            rv.setViewVisibility(R.id.num_row, if (none) View.GONE else View.VISIBLE)
            rv.setViewVisibility(R.id.comb_container, if (!none && combined) View.VISIBLE else View.GONE)
            rv.setViewVisibility(R.id.sep_container, if (!none && !combined) View.VISIBLE else View.GONE)

            // Power saving: the same picture frozen (static drawables) instead of the animated orbits.
            val anim = !Look.powerSave(ctx)
            val cOn = combined
            val lOrbit = !combined && lOn
            val rOrbit = !combined && rOn
            // speed setting shifts which drawable of the speed ladder is shown
            val sp = Look.speed(ctx)
            showOnly(ctx, rv, "c", if (anim && cOn) level((l + r) / 2) + sp else -1)
            showOnly(ctx, rv, "l", if (anim && lOrbit) level(l) + sp else -1)
            showOnly(ctx, rv, "r", if (anim && rOrbit) level(r) + sp else -1)

            // idle logo: glow strength picks the drawable, size is set with padding inside its box
            val glowId = ctx.resources.getIdentifier("logo_big_g${Look.glow(ctx)}", "drawable", ctx.packageName)
            if (glowId != 0) rv.setImageViewResource(R.id.idle_logo, glowId)
            val boxOf = { size: Int -> size * (24 + 2 * WidgetSizes.BIG_PAD) / 24f }
            val padDp = (boxOf(WidgetSizes.BIG_LOGO_MAX) - boxOf(Look.bigLogo(ctx))) / 2f
            val padPx = (padDp * scale * ctx.resources.displayMetrics.density).toInt()
            rv.setViewPadding(R.id.idle_logo, padPx, padPx, padPx, padPx)
            rv.setViewVisibility(R.id.st_c, if (!anim && cOn) View.VISIBLE else View.GONE)
            rv.setViewVisibility(R.id.st_l, if (!anim && lOrbit) View.VISIBLE else View.GONE)
            rv.setViewVisibility(R.id.st_r, if (!anim && rOrbit) View.VISIBLE else View.GONE)
            rv.setViewVisibility(R.id.idle_tw, if (anim) View.VISIBLE else View.GONE)

            // One bud missing: it, its orbit and its number vanish (the other stays where it is).
            val lVis = if (lOn) View.VISIBLE else View.INVISIBLE
            val rVis = if (rOn) View.VISIBLE else View.INVISIBLE
            rv.setViewVisibility(R.id.bud_l_sep, lVis)
            rv.setViewVisibility(R.id.bud_r_sep, rVis)
            rv.setViewVisibility(R.id.pct_left, lVis)
            rv.setViewVisibility(R.id.pct_right, rVis)
            rv.setViewVisibility(R.id.pulse, if (known && anim) View.VISIBLE else View.GONE)
            rv.setViewVisibility(R.id.pulse_static, if (known && !anim) View.VISIBLE else View.GONE)
            rv.setViewVisibility(R.id.divider, if (known) View.VISIBLE else View.INVISIBLE)

            if (lOn) rv.setImageViewBitmap(R.id.pct_left, DotMatrix.render("$l%", textColor, Look.font(ctx)))
            if (rOn) rv.setImageViewBitmap(R.id.pct_right, DotMatrix.render("$r%", textColor, Look.font(ctx)))

            val refresh = PendingIntent.getForegroundService(
                ctx, 0,
                Intent(ctx, BatteryService::class.java).setAction(BatteryService.ACTION_REFRESH),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            rv.setOnClickPendingIntent(R.id.widget_root, refresh)
            return rv
        }
    }
}

/** User-tunable look. */
object Look {
    private const val PREFS = "look"
    fun bgAlpha(ctx: Context): Int =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt("bgAlpha", 190)

    fun setBgAlpha(ctx: Context, a: Int) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt("bgAlpha", a).apply()
        BudsWidgetProvider.updateAll(ctx)
    }

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Buds within this many percent of each other share one orbit (0..20). */
    fun sameThreshold(ctx: Context): Int = prefs(ctx).getInt("sameThreshold", 10)

    fun setSameThreshold(ctx: Context, v: Int) {
        prefs(ctx).edit().putInt("sameThreshold", v).apply()
        BudsWidgetProvider.updateAll(ctx)
    }

    /** Power saving: no widget animation and a slower battery poll. */
    fun powerSave(ctx: Context): Boolean = prefs(ctx).getBoolean("powerSave", false)

    fun setPowerSave(ctx: Context, on: Boolean) {
        prefs(ctx).edit().putBoolean("powerSave", on).apply()
        BudsWidgetProvider.updateAll(ctx)
    }

    /** How often the battery is polled, minutes (1..10). */
    fun pollMinutes(ctx: Context): Int = prefs(ctx).getInt("pollMinutes", 1)
    fun setPollMinutes(ctx: Context, v: Int) { prefs(ctx).edit().putInt("pollMinutes", v).apply() }

    /** Star speed: 0 (slowest) .. SPEED_MAX (fastest); the default is the original speed. */
    fun speed(ctx: Context): Int = prefs(ctx).getInt("speed", WidgetSizes.SPEED_DEFAULT)
    fun setSpeed(ctx: Context, v: Int) { prefs(ctx).edit().putInt("speed", v).apply(); BudsWidgetProvider.updateAll(ctx) }

    /** Size of the lone Huawei logo (no earbud connected), dp on the 180dp card. */
    fun bigLogo(ctx: Context): Int = prefs(ctx).getInt("bigLogo", WidgetSizes.BIG_LOGO_DEFAULT)
    fun setBigLogo(ctx: Context, v: Int) { prefs(ctx).edit().putInt("bigLogo", v).apply(); BudsWidgetProvider.updateAll(ctx) }

    /** Glow of the lone logo: 0 (none) .. GLOW_STEPS-1. */
    fun glow(ctx: Context): Int = prefs(ctx).getInt("glow", WidgetSizes.GLOW_DEFAULT)
    fun setGlow(ctx: Context, v: Int) { prefs(ctx).edit().putInt("glow", v).apply(); BudsWidgetProvider.updateAll(ctx) }

    fun font(ctx: Context): String =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("font", "dots") ?: "dots"

    fun setFont(ctx: Context, id: String) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("font", id).apply()
        BudsWidgetProvider.updateAll(ctx)
    }

    /** Marker for "the original mauve gradient card" instead of a flat colour. */
    const val GRADIENT = 0

    fun bgColor(ctx: Context): Int =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt("bgColor", GRADIENT)

    fun setBgColor(ctx: Context, c: Int) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt("bgColor", c).apply()
        BudsWidgetProvider.updateAll(ctx)
    }
}
