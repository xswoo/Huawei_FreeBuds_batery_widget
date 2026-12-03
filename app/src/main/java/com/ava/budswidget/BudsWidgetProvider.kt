package com.ava.budswidget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.TypedValue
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
        fun buildResponsive(ctx: Context, s: BudsState): RemoteViews {
            val round = Look.round(ctx)
            val layouts = if (round) WidgetSizes.roundLayouts else WidgetSizes.layouts
            return RemoteViews(layouts.associate { (layout, w, h) ->
                SizeF(w, h) to build(ctx, s, layout, w / WidgetSizes.CARD_W)
            })
        }

        /** layout = null: the unscaled layout of the chosen shape (the app's own preview). */
        fun build(ctx: Context, s: BudsState, layout: Int? = null, scale: Float = 1f): RemoteViews =
            if (Look.round(ctx)) buildRound(ctx, s, layout ?: R.layout.widget_round, scale)
            else buildSquare(ctx, s, layout ?: R.layout.widget_buds, scale)

        /** Background: the gradient card, or a flat card in the colour the user picked. */
        private fun background(ctx: Context, rv: RemoteViews) {
            val bgColor = Look.bgColor(ctx)
            val bgAlpha = Look.bgAlpha(ctx)
            rv.setViewVisibility(R.id.card_bg, if (bgColor == Look.GRADIENT) View.VISIBLE else View.GONE)
            rv.setViewVisibility(R.id.card_solid, if (bgColor == Look.GRADIENT) View.GONE else View.VISIBLE)
            rv.setInt(R.id.card_bg, "setImageAlpha", bgAlpha)
            rv.setInt(R.id.card_solid, "setColorFilter", bgColor or 0xFF000000.toInt())
            rv.setInt(R.id.card_solid, "setImageAlpha", bgAlpha)
        }

        /** Idle logo: glow strength picks the drawable, size is set with padding inside its box. */
        private fun idleLogo(ctx: Context, rv: RemoteViews, scale: Float) {
            val glowId = ctx.resources.getIdentifier("logo_big_g${Look.glow(ctx)}", "drawable", ctx.packageName)
            if (glowId != 0) rv.setImageViewResource(R.id.idle_logo, glowId)
            val boxOf = { size: Int -> size * (24 + 2 * WidgetSizes.BIG_PAD) / 24f }
            val padDp = (boxOf(WidgetSizes.BIG_LOGO_MAX) - boxOf(Look.bigLogo(ctx))) / 2f
            val padPx = (padDp * scale * ctx.resources.displayMetrics.density).toInt()
            rv.setViewPadding(R.id.idle_logo, padPx, padPx, padPx, padPx)
        }

        private fun refreshIntent(ctx: Context, rv: RemoteViews) {
            val refresh = PendingIntent.getForegroundService(
                ctx, 0,
                Intent(ctx, BatteryService::class.java).setAction(BatteryService.ACTION_REFRESH),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            rv.setOnClickPendingIntent(R.id.widget_root, refresh)
        }

        /**
         * Round version: no orbits. The earbuds are their own charge gauges, the logo sits on top,
         * the pink star between them; an optional number row below. Without numbers, buds and star
         * sit at the circle's centre.
         */
        private fun buildRound(ctx: Context, s: BudsState, layout: Int, scale: Float): RemoteViews {
            val rv = RemoteViews(ctx.packageName, layout)
            background(ctx, rv)
            val l = if (s.connected) s.left else -1
            val r = if (s.connected) s.right else -1
            val lOn = l in 1..100
            val rOn = r in 1..100
            val none = !lOn && !rOn
            val anim = !Look.powerSave(ctx)

            rv.setViewVisibility(R.id.idle_container, if (none) View.VISIBLE else View.GONE)
            rv.setViewVisibility(R.id.r_content, if (none) View.GONE else View.VISIBLE)
            rv.setViewVisibility(R.id.r_tw, if (anim && (none || Look.roundTwinkles(ctx))) View.VISIBLE else View.GONE)
            idleLogo(ctx, rv, scale)
            refreshIntent(ctx, rv)
            if (none) return rv

            val mode = Look.roundNumbers(ctx)
            val each = mode == Look.NUM_EACH
            val single = mode == Look.NUM_SINGLE && lOn && rOn && abs(l - r) <= Look.sameThreshold(ctx)
            val nums = each || single
            val big = Look.roundBig(ctx)
            val budH = if (big) WidgetSizes.R_BIG_H else WidgetSizes.R_SMALL_H
            val budW = budH * WidgetSizes.BUD_ASPECT
            val dx = if (big) WidgetSizes.R_BIG_DX else WidgetSizes.R_SMALL_DX
            val cy = when {
                nums && big -> WidgetSizes.R_BIG_CY_NUM
                nums -> WidgetSizes.R_SMALL_CY_NUM
                big -> WidgetSizes.R_BIG_CY
                else -> WidgetSizes.R_SMALL_CY
            }
            val numY = if (big) WidgetSizes.R_BIG_NUM_Y else WidgetSizes.R_SMALL_NUM_Y
            val c = WidgetSizes.CARD_W / 2
            val dip = TypedValue.COMPLEX_UNIT_DIP
            fun place(id: Int, x: Float, y: Float) {
                rv.setViewLayoutMargin(id, RemoteViews.MARGIN_START, x * scale, dip)
                rv.setViewLayoutMargin(id, RemoteViews.MARGIN_TOP, y * scale, dip)
            }

            val color = Look.roundColorValue(ctx)
            for ((id, on, pct, left) in listOf(
                Quad(R.id.r_bud_l, lOn, l, true), Quad(R.id.r_bud_r, rOn, r, false),
            )) {
                rv.setViewVisibility(id, if (on) View.VISIBLE else View.GONE)
                if (!on) continue
                rv.setImageViewBitmap(id, BudGauge.render(ctx, left, pct, color))
                rv.setViewLayoutWidth(id, budW * scale, dip)
                rv.setViewLayoutHeight(id, budH * scale, dip)
                place(id, (if (left) c - dx else c + dx) - budW / 2, cy - budH / 2)
            }

            // the pink star stays, also with a single bud
            val st = WidgetSizes.R_STAR
            rv.setViewVisibility(R.id.pulse, if (anim) View.VISIBLE else View.GONE)
            rv.setViewVisibility(R.id.pulse_static, if (anim) View.GONE else View.VISIBLE)
            place(R.id.pulse, c - st / 2, cy - st / 2)
            place(R.id.pulse_static, c - st / 2, cy - st / 2)

            rv.setViewVisibility(R.id.r_nums, if (nums) View.VISIBLE else View.GONE)
            if (nums) {
                rv.setViewLayoutMargin(R.id.r_nums, RemoteViews.MARGIN_TOP, (numY - WidgetSizes.R_NUM_ROW / 2) * scale, dip)
                val textColor = ctx.getColor(R.color.dot_text)
                val font = Look.font(ctx)
                rv.setViewVisibility(R.id.r_pct_l, if (each && lOn) View.VISIBLE else View.GONE)
                rv.setViewVisibility(R.id.r_pct_r, if (each && rOn) View.VISIBLE else View.GONE)
                rv.setViewVisibility(R.id.r_div, if (each && lOn && rOn) View.VISIBLE else View.GONE)
                rv.setViewVisibility(R.id.r_pct_c, if (single) View.VISIBLE else View.GONE)
                if (each && lOn) rv.setImageViewBitmap(R.id.r_pct_l, DotMatrix.render("$l%", textColor, font))
                if (each && rOn) rv.setImageViewBitmap(R.id.r_pct_r, DotMatrix.render("$r%", textColor, font))
                if (single) rv.setImageViewBitmap(R.id.r_pct_c, DotMatrix.render("${minOf(l, r)}%", textColor, font))
            }
            return rv
        }

        private data class Quad(val id: Int, val on: Boolean, val pct: Int, val left: Boolean)

        private fun buildSquare(ctx: Context, s: BudsState, layout: Int, scale: Float): RemoteViews {
            val rv = RemoteViews(ctx.packageName, layout)
            val textColor = ctx.getColor(R.color.dot_text)
            background(ctx, rv)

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
            // earbud style: white silhouettes or line-art outlines
            val outline = Look.budOutline(ctx)
            val leftArt = if (outline) R.drawable.bud_left_outline else R.drawable.bud_left
            val rightArt = if (outline) R.drawable.bud_right_outline else R.drawable.bud_right
            rv.setImageViewResource(R.id.bud_l_sep, leftArt)
            rv.setImageViewResource(R.id.bud_l_comb, leftArt)
            rv.setImageViewResource(R.id.bud_r_sep, rightArt)
            rv.setImageViewResource(R.id.bud_r_comb, rightArt)

            // speed setting shifts which drawable of the speed ladder is shown
            val sp = Look.speed(ctx)
            showOnly(ctx, rv, "c", if (anim && cOn) level((l + r) / 2) + sp else -1)
            showOnly(ctx, rv, "l", if (anim && lOrbit) level(l) + sp else -1)
            showOnly(ctx, rv, "r", if (anim && rOrbit) level(r) + sp else -1)

            idleLogo(ctx, rv, scale)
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

            refreshIntent(ctx, rv)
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

    /** Earbuds drawn as line-art outlines instead of white silhouettes. */
    fun budOutline(ctx: Context): Boolean = prefs(ctx).getBoolean("budOutline", false)
    fun setBudOutline(ctx: Context, on: Boolean) { prefs(ctx).edit().putBoolean("budOutline", on).apply(); BudsWidgetProvider.updateAll(ctx) }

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

    // ---- round version
    /** Widget shape: round instead of the square card. */
    fun round(ctx: Context): Boolean = prefs(ctx).getBoolean("round", false)
    fun setRound(ctx: Context, on: Boolean) { prefs(ctx).edit().putBoolean("round", on).apply(); BudsWidgetProvider.updateAll(ctx) }

    /** Round: big or small earbuds. */
    fun roundBig(ctx: Context): Boolean = prefs(ctx).getBoolean("roundBig", true)
    fun setRoundBig(ctx: Context, on: Boolean) { prefs(ctx).edit().putBoolean("roundBig", on).apply(); BudsWidgetProvider.updateAll(ctx) }

    const val NUM_NONE = 0
    const val NUM_EACH = 1
    const val NUM_SINGLE = 2
    /** Round: no numbers, one under each bud, or one shared number (the lower) when both buds are about equal. */
    fun roundNumbers(ctx: Context): Int = prefs(ctx).getInt("roundNumbers", NUM_SINGLE)
    fun setRoundNumbers(ctx: Context, v: Int) { prefs(ctx).edit().putInt("roundNumbers", v).apply(); BudsWidgetProvider.updateAll(ctx) }

    /** Round: glitter over the background (costs a little battery). */
    fun roundTwinkles(ctx: Context): Boolean = prefs(ctx).getBoolean("roundTwinkles", true)
    fun setRoundTwinkles(ctx: Context, on: Boolean) { prefs(ctx).edit().putBoolean("roundTwinkles", on).apply(); BudsWidgetProvider.updateAll(ctx) }

    /** Marker for "the system accent colour" (Material You) as the bud fill. */
    const val SYSTEM_COLOR = 1
    /** Round: fill colour of the earbud gauges. */
    fun roundColor(ctx: Context): Int = prefs(ctx).getInt("roundColor", android.graphics.Color.WHITE)
    fun setRoundColor(ctx: Context, c: Int) { prefs(ctx).edit().putInt("roundColor", c).apply(); BudsWidgetProvider.updateAll(ctx) }
    fun roundColorValue(ctx: Context): Int = roundColor(ctx).let {
        if (it == SYSTEM_COLOR) ctx.getColor(android.R.color.system_accent1_200) else it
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
