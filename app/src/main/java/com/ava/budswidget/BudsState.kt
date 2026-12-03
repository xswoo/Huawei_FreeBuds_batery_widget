package com.ava.budswidget

import android.content.Context

/** Last known earbud state, persisted so the widget can redraw any time. */
data class BudsState(
    val connected: Boolean,
    val left: Int,      // 0..100, or -1 when unknown
    val right: Int,
    val case: Int,
    val updatedAt: Long,
) {
    companion object {
        private const val PREFS = "buds_state"

        fun load(ctx: Context): BudsState {
            val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            return BudsState(
                connected = p.getBoolean("connected", false),
                left = p.getInt("left", -1),
                right = p.getInt("right", -1),
                case = p.getInt("case", -1),
                updatedAt = p.getLong("updatedAt", 0),
            )
        }

        fun save(ctx: Context, s: BudsState) {
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putBoolean("connected", s.connected)
                .putInt("left", s.left)
                .putInt("right", s.right)
                .putInt("case", s.case)
                .putLong("updatedAt", s.updatedAt)
                .apply()
            BudsWidgetProvider.updateAll(ctx, s)
        }

        fun setDisconnected(ctx: Context) {
            save(ctx, load(ctx).copy(connected = false))
        }
    }
}

/** Which earbuds to talk to: chosen via companion pairing, or auto-detected by name. */
object DeviceStore {
    private const val PREFS = "device"

    fun address(ctx: Context): String? =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("address", null)

    fun setAddress(ctx: Context, address: String) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("address", address).apply()
    }

    fun looksLikeBuds(name: String?): Boolean =
        name != null && name.contains("FreeBuds", ignoreCase = true)
}

/** Small in-memory + prefs log so the app screen can show what happened (for debugging). */
object DebugLog {
    private const val PREFS = "debug_log"
    private const val MAX = 60

    @Synchronized
    fun add(ctx: Context, line: String) {
        android.util.Log.i("BudsWidget", line)
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val time = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US).format(java.util.Date())
        val lines = (p.getString("log", "") ?: "").lines().filter { it.isNotBlank() }.takeLast(MAX - 1) + "$time  $line"
        p.edit().putString("log", lines.joinToString("\n")).apply()
    }

    fun read(ctx: Context): String =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("log", "") ?: ""
}
